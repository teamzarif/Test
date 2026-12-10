package com.example.engine

import android.os.Build
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class DzScriptEngine(
    private val onPrint: (String, TerminalLineKind) -> Unit,
    private val onRequestInput: suspend (String) -> String,
    private val onClear: () -> Unit,
) {
    private val globals = linkedMapOf<String, Any?>()
    private val functions = linkedMapOf<String, PyFunction>()
    private val secureRandom = SecureRandom()

    data class PyFunction(val params: List<String>, val body: List<LineNode>)
    data class LineNode(val indent: Int, val text: String, val lineNumber: Int)
    private class ReturnSignal(val value: Any?) : Throwable()

    suspend fun runScript(source: String) {
        globals.clear()
        functions.clear()
        val lines = parseLines(source)
        executeBlock(lines, globals, maxSteps = 25_000)
    }

    suspend fun evaluateInteractiveCommand(rawCommand: String) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return

        when {
            cmd.equals("help", ignoreCase = true) -> {
                onPrint("\u001B[38;5;51mDZ Team Terminal Commands:\u001B[0m", TerminalLineKind.SYSTEM)
                onPrint("  sysinfo       Show Android runtime & device architecture", TerminalLineKind.OUTPUT)
                onPrint("  modules       List built-in Python-compatible runtime modules", TerminalLineKind.OUTPUT)
                onPrint("  keygen [TAG]  Generate a cryptographic DZ Team passkey", TerminalLineKind.OUTPUT)
                onPrint("  hash <text>   Compute SHA-256 digest of text", TerminalLineKind.OUTPUT)
                onPrint("  b64 <text>    Encode text to Base64", TerminalLineKind.OUTPUT)
                onPrint("  env           Inspect active script variables", TerminalLineKind.OUTPUT)
                onPrint("  clear         Clear terminal output", TerminalLineKind.OUTPUT)
                onPrint("  <expr>        Run Python expression, e.g. print(2 ** 16)", TerminalLineKind.OUTPUT)
            }
            cmd.equals("clear", ignoreCase = true) -> onClear()
            cmd.equals("sysinfo", ignoreCase = true) -> printSysInfo()
            cmd.equals("modules", ignoreCase = true) -> printModules()
            cmd.equals("env", ignoreCase = true) -> {
                if (globals.isEmpty()) {
                    onPrint("\u001B[38;5;245m(no active script variables in memory)\u001B[0m", TerminalLineKind.SYSTEM)
                } else {
                    globals.forEach { (k, v) ->
                        onPrint("  \u001B[38;5;51m$k\u001B[0m = ${formatRepr(v)}", TerminalLineKind.OUTPUT)
                    }
                }
            }
            cmd.startsWith("keygen", ignoreCase = true) -> {
                val prefix = cmd.removePrefix("keygen").trim().uppercase(Locale.US).ifBlank { "DZ" }
                val key = generateAccessKey(prefix)
                onPrint("\u001B[38;5;46m[KEY]\u001B[0m $key", TerminalLineKind.SUCCESS)
            }
            cmd.startsWith("hash ", ignoreCase = true) -> {
                val payload = cmd.substring(5)
                onPrint("\u001B[38;5;51mSHA-256:\u001B[0m ${sha256(payload)}", TerminalLineKind.OUTPUT)
            }
            cmd.startsWith("b64 ", ignoreCase = true) -> {
                val payload = cmd.substring(4)
                val encoded = Base64.encodeToString(payload.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                onPrint("\u001B[38;5;51mBase64:\u001B[0m $encoded", TerminalLineKind.OUTPUT)
            }
            else -> {
                try {
                    val parsed = parseLines(cmd)
                    if (parsed.isNotEmpty()) {
                        val line = parsed.first().text
                        val isStatement = line.startsWith("print") || line.contains("=") && !line.contains("==")
                        if (isStatement) {
                            executeBlock(parsed, globals, maxSteps = 5_000)
                        } else {
                            val result = evalExpr(line, globals)
                            if (result != null && result != Unit) {
                                onPrint(formatOutput(result), TerminalLineKind.OUTPUT)
                            }
                        }
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    onPrint("\u001B[38;5;203m[EvalError]\u001B[0m ${e.message ?: "Invalid syntax"}", TerminalLineKind.ERROR)
                }
            }
        }
    }

    private fun parseLines(source: String): List<LineNode> {
        return source.lines().mapIndexedNotNull { idx, raw ->
            val clean = stripTrailingComment(raw)
            if (clean.isBlank()) null
            else {
                val indent = raw.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                LineNode(indent = indent, text = clean.trim(), lineNumber = idx + 1)
            }
        }
    }

    private fun stripTrailingComment(line: String): String {
        var inSingle = false
        var inDouble = false
        var escaped = false
        for (i in line.indices) {
            val ch = line[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\') {
                escaped = true
                continue
            }
            if (ch == '\'' && !inDouble) inSingle = !inSingle
            else if (ch == '"' && !inSingle) inDouble = !inDouble
            else if (ch == '#' && !inSingle && !inDouble) return line.substring(0, i)
        }
        return line
    }

    private suspend fun executeBlock(
        nodes: List<LineNode>,
        scope: MutableMap<String, Any?>,
        maxSteps: Int
    ) {
        var idx = 0
        var steps = 0
        while (idx < nodes.size) {
            if (++steps > maxSteps) {
                throw IllegalStateException("Execution safety limit reached ($maxSteps steps)")
            }
            val node = nodes[idx]
            val line = node.text

            when {
                line == "pass" -> idx++
                line.startsWith("import ") || line.startsWith("from ") -> idx++
                line.startsWith("return ") -> {
                    val value = evalExpr(line.removePrefix("return ").trim(), scope)
                    throw ReturnSignal(value)
                }
                line == "return" -> throw ReturnSignal(null)
                line.startsWith("def ") && line.endsWith(":") -> {
                    val header = line.removePrefix("def ").removeSuffix(":").trim()
                    val parenStart = header.indexOf('(')
                    val parenEnd = header.lastIndexOf(')')
                    if (parenStart <= 0 || parenEnd < parenStart) {
                        throw IllegalArgumentException("Line ${node.lineNumber}: Invalid function definition")
                    }
                    val fnName = header.substring(0, parenStart).trim()
                    val params = header.substring(parenStart + 1, parenEnd)
                        .split(',')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    val (body, nextIdx) = collectBlock(nodes, idx + 1, node.indent)
                    functions[fnName] = PyFunction(params, body)
                    idx = nextIdx
                }
                line.startsWith("if ") && line.endsWith(":") -> {
                    var branchTaken = false
                    var cursor = idx
                    while (cursor < nodes.size) {
                        val cur = nodes[cursor]
                        if (cur.indent != node.indent) break
                        val condExpr = when {
                            cursor == idx && cur.text.startsWith("if ") && cur.text.endsWith(":") ->
                                cur.text.removePrefix("if ").removeSuffix(":").trim()
                            cur.text.startsWith("elif ") && cur.text.endsWith(":") ->
                                cur.text.removePrefix("elif ").removeSuffix(":").trim()
                            cur.text == "else:" -> null
                            else -> break
                        }
                        val (body, nextIdx) = collectBlock(nodes, cursor + 1, node.indent)
                        if (!branchTaken) {
                            val match = if (condExpr == null) true else isTruthy(evalExpr(condExpr, scope))
                            if (match) {
                                executeBlock(body, scope, maxSteps)
                                branchTaken = true
                            }
                        }
                        cursor = nextIdx
                        if (condExpr == null) break
                    }
                    idx = cursor
                }
                line.startsWith("for ") && line.endsWith(":") -> {
                    val header = line.removePrefix("for ").removeSuffix(":").trim()
                    val inIdx = header.indexOf(" in ")
                    if (inIdx <= 0) throw IllegalArgumentException("Line ${node.lineNumber}: Invalid for loop")
                    val targetVar = header.substring(0, inIdx).trim()
                    val iterExpr = header.substring(inIdx + 4).trim()
                    val (body, nextIdx) = collectBlock(nodes, idx + 1, node.indent)
                    val iterable = toIterable(evalExpr(iterExpr, scope))
                    for (item in iterable) {
                        scope[targetVar] = item
                        executeBlock(body, scope, maxSteps)
                    }
                    idx = nextIdx
                }
                line.startsWith("while ") && line.endsWith(":") -> {
                    val condExpr = line.removePrefix("while ").removeSuffix(":").trim()
                    val (body, nextIdx) = collectBlock(nodes, idx + 1, node.indent)
                    var loopCount = 0
                    while (isTruthy(evalExpr(condExpr, scope))) {
                        if (++loopCount > 2_000) {
                            throw IllegalStateException("Line ${node.lineNumber}: While loop exceeded 2,000 iterations")
                        }
                        executeBlock(body, scope, maxSteps)
                        delay(1)
                    }
                    idx = nextIdx
                }
                line == "try:" -> {
                    val (tryBody, afterTry) = collectBlock(nodes, idx + 1, node.indent)
                    var cursor = afterTry
                    var exceptBody: List<LineNode> = emptyList()
                    var exceptVar: String? = null
                    if (cursor < nodes.size && nodes[cursor].indent == node.indent &&
                        (nodes[cursor].text == "except:" || (nodes[cursor].text.startsWith("except ") && nodes[cursor].text.endsWith(":")))
                    ) {
                        val exHeader = nodes[cursor].text.removeSuffix(":").trim()
                        if (exHeader.contains(" as ")) {
                            exceptVar = exHeader.substringAfter(" as ").trim()
                        }
                        val collected = collectBlock(nodes, cursor + 1, node.indent)
                        exceptBody = collected.first
                        cursor = collected.second
                    }
                    try {
                        executeBlock(tryBody, scope, maxSteps)
                    } catch (c: CancellationException) {
                        throw c
                    } catch (r: ReturnSignal) {
                        throw r
                    } catch (e: Exception) {
                        if (exceptVar != null) scope[exceptVar] = e.message ?: "Error"
                        executeBlock(exceptBody, scope, maxSteps)
                    }
                    idx = cursor
                }
                else -> {
                    executeSimpleStatement(line, scope, node.lineNumber)
                    idx++
                }
            }
        }
    }

    private fun collectBlock(nodes: List<LineNode>, startIdx: Int, parentIndent: Int): Pair<List<LineNode>, Int> {
        val result = mutableListOf<LineNode>()
        var idx = startIdx
        while (idx < nodes.size && nodes[idx].indent > parentIndent) {
            result.add(nodes[idx])
            idx++
        }
        return result to idx
    }

    private suspend fun executeSimpleStatement(line: String, scope: MutableMap<String, Any?>, lineNumber: Int) {
        val augOps = listOf("+=", "-=", "*=", "/=")
        for (op in augOps) {
            val pos = findTopLevelToken(line, op)
            if (pos > 0) {
                val varName = line.substring(0, pos).trim()
                val rhs = evalExpr(line.substring(pos + op.length).trim(), scope)
                val current = scope[varName]
                scope[varName] = when (op) {
                    "+=" -> addValues(current, rhs)
                    "-=" -> subValues(current, rhs)
                    "*=" -> mulValues(current, rhs)
                    "/=" -> divValues(current, rhs)
                    else -> rhs
                }
                return
            }
        }

        val eqPos = findAssignmentIndex(line)
        if (eqPos > 0) {
            val lhs = line.substring(0, eqPos).trim()
            val rhs = line.substring(eqPos + 1).trim()
            scope[lhs] = evalExpr(rhs, scope)
            return
        }

        evalExpr(line, scope)
    }

    private fun findAssignmentIndex(line: String): Int {
        var inSingle = false
        var inDouble = false
        var depth = 0
        for (i in line.indices) {
            val ch = line[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble -> {
                    if (ch == '(' || ch == '[' || ch == '{') depth++
                    else if (ch == ')' || ch == ']' || ch == '}') depth--
                    else if (ch == '=' && depth == 0) {
                        val prev = line.getOrNull(i - 1)
                        val next = line.getOrNull(i + 1)
                        if (prev !in listOf('=', '!', '<', '>') && next != '=') {
                            return i
                        }
                    }
                }
            }
        }
        return -1
    }

    private fun findTopLevelToken(line: String, token: String): Int {
        var inSingle = false
        var inDouble = false
        var depth = 0
        for (i in 0..(line.length - token.length)) {
            val ch = line[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble -> {
                    if (ch == '(' || ch == '[' || ch == '{') depth++
                    else if (ch == ')' || ch == ']' || ch == '}') depth--
                    if (depth == 0 && line.startsWith(token, i)) return i
                }
            }
        }
        return -1
    }

    private suspend fun evalExpr(raw: String, scope: MutableMap<String, Any?>): Any? {
        val expr = raw.trim()
        if (expr.isEmpty()) return null

        // Strip matching outer parentheses
        if (expr.startsWith("(") && expr.endsWith(")") && matchingOuterParen(expr)) {
            return evalExpr(expr.substring(1, expr.length - 1), scope)
        }

        // Boolean operators: or, and
        findTopLevelKeyword(expr, " or ")?.let { idx ->
            val left = evalExpr(expr.substring(0, idx), scope)
            return if (isTruthy(left)) left else evalExpr(expr.substring(idx + 4), scope)
        }
        findTopLevelKeyword(expr, " and ")?.let { idx ->
            val left = evalExpr(expr.substring(0, idx), scope)
            return if (!isTruthy(left)) left else evalExpr(expr.substring(idx + 5), scope)
        }
        if (expr.startsWith("not ")) {
            return !isTruthy(evalExpr(expr.substring(4), scope))
        }

        // Comparisons
        for (op in listOf("==", "!=", ">=", "<=", ">", "<", " in ")) {
            val pos = if (op == " in ") findTopLevelKeyword(expr, op) else findTopLevelComparison(expr, op)
            if (pos != null && pos > 0) {
                val left = evalExpr(expr.substring(0, pos), scope)
                val right = evalExpr(expr.substring(pos + op.length), scope)
                return compareValues(left, right, op)
            }
        }

        // Addition / subtraction
        findTopLevelLastPlusMinus(expr)?.let { (idx, op) ->
            val left = evalExpr(expr.substring(0, idx), scope)
            val right = evalExpr(expr.substring(idx + 1), scope)
            return if (op == '+') addValues(left, right) else subValues(left, right)
        }

        // Multiplication / division / modulo
        findTopLevelLastMulDiv(expr)?.let { (idx, op) ->
            val left = evalExpr(expr.substring(0, idx), scope)
            val right = evalExpr(expr.substring(idx + op.length), scope)
            return when (op) {
                "*" -> mulValues(left, right)
                "//" -> floorDivValues(left, right)
                "/" -> divValues(left, right)
                "%" -> modValues(left, right)
                else -> null
            }
        }

        // Power **
        val powIdx = findTopLevelToken(expr, "**")
        if (powIdx > 0) {
            val base = toDouble(evalExpr(expr.substring(0, powIdx), scope))
            val exp = toDouble(evalExpr(expr.substring(powIdx + 2), scope))
            val res = base.pow(exp)
            return if (res % 1.0 == 0.0 && abs(res) < 1e12) res.toLong() else res
        }

        // Unary minus
        if (expr.startsWith("-")) {
            val v = evalExpr(expr.substring(1), scope)
            return when (v) {
                is Long -> -v
                is Int -> -v.toLong()
                is Double -> -v
                else -> throw IllegalArgumentException("Cannot negate $v")
            }
        }

        // Literals
        if (expr == "True") return true
        if (expr == "False") return false
        if (expr == "None") return null
        if ((expr.startsWith("f\"") && expr.endsWith("\"")) || (expr.startsWith("f'") && expr.endsWith("'"))) {
            return evalFString(expr.substring(2, expr.length - 1), scope)
        }
        if ((expr.startsWith("\"") && expr.endsWith("\"")) || (expr.startsWith("'") && expr.endsWith("'"))) {
            return unescapeString(expr.substring(1, expr.length - 1))
        }
        if (expr.startsWith("[") && expr.endsWith("]")) {
            val inner = expr.substring(1, expr.length - 1).trim()
            if (inner.isEmpty()) return mutableListOf<Any?>()
            return splitTopLevelArgs(inner).map { evalExpr(it, scope) }.toMutableList()
        }
        if (expr.startsWith("{") && expr.endsWith("}")) {
            val inner = expr.substring(1, expr.length - 1).trim()
            val map = linkedMapOf<Any?, Any?>()
            if (inner.isNotEmpty()) {
                for (entry in splitTopLevelArgs(inner)) {
                    val colon = findTopLevelToken(entry, ":")
                    if (colon > 0) {
                        val k = evalExpr(entry.substring(0, colon), scope)
                        val v = evalExpr(entry.substring(colon + 1), scope)
                        map[k] = v
                    }
                }
            }
            return map
        }
        expr.toLongOrNull()?.let { return it }
        expr.toDoubleOrNull()?.let { return it }

        // Indexing obj[idx]
        if (expr.endsWith("]") && expr.contains("[")) {
            val openIdx = findMatchingOpenBracket(expr)
            if (openIdx > 0) {
                val target = evalExpr(expr.substring(0, openIdx), scope)
                val indexVal = evalExpr(expr.substring(openIdx + 1, expr.length - 1), scope)
                return indexInto(target, indexVal)
            }
        }

        // Function / method call
        if (expr.endsWith(")") && expr.contains("(")) {
            val openParen = findMatchingOpenParen(expr)
            if (openParen > 0) {
                val callee = expr.substring(0, openParen).trim()
                val rawArgs = expr.substring(openParen + 1, expr.length - 1).trim()
                val argStrings = if (rawArgs.isEmpty()) emptyList() else splitTopLevelArgs(rawArgs)
                return callFunction(callee, argStrings, scope)
            }
        }

        // Attribute access e.g. math.pi
        if (expr.contains(".")) {
            val dot = expr.lastIndexOf('.')
            val receiver = expr.substring(0, dot).trim()
            val prop = expr.substring(dot + 1).trim()
            if (receiver == "math" && prop == "pi") return Math.PI
            if (receiver == "math" && prop == "e") return Math.E
        }

        // Variable lookup
        if (scope.containsKey(expr)) return scope[expr]
        if (globals.containsKey(expr)) return globals[expr]

        throw IllegalArgumentException("Unknown symbol or expression: '$expr'")
    }

    private suspend fun callFunction(
        callee: String,
        argStrings: List<String>,
        scope: MutableMap<String, Any?>
    ): Any? {
        val positional = mutableListOf<Any?>()
        val named = linkedMapOf<String, Any?>()
        for (a in argStrings) {
            val eq = findAssignmentIndex(a)
            if (eq > 0 && a.substring(0, eq).trim().all { it.isLetterOrDigit() || it == '_' }) {
                named[a.substring(0, eq).trim()] = evalExpr(a.substring(eq + 1), scope)
            } else {
                positional.add(evalExpr(a, scope))
            }
        }

        // Check method calls receiver.method(...)
        val dot = callee.lastIndexOf('.')
        if (dot > 0) {
            val receiver = callee.substring(0, dot).trim()
            val method = callee.substring(dot + 1).trim()
            when (receiver) {
                "time" -> return when (method) {
                    "sleep" -> {
                        val secs = toDouble(positional.firstOrNull() ?: 0.5).coerceIn(0.0, 30.0)
                        delay((secs * 1000.0).toLong())
                        null
                    }
                    "time" -> System.currentTimeMillis() / 1000.0
                    "strftime" -> {
                        val fmt = positional.firstOrNull()?.toString() ?: "%H:%M:%S"
                        val javaFmt = fmt.replace("%Y", "yyyy").replace("%m", "MM").replace("%d", "dd")
                            .replace("%H", "HH").replace("%M", "mm").replace("%S", "ss")
                        SimpleDateFormat(javaFmt, Locale.US).format(Date())
                    }
                    else -> throw IllegalArgumentException("Unknown time.$method")
                }
                "math" -> return when (method) {
                    "sqrt" -> sqrt(toDouble(positional.first()))
                    "pow" -> toDouble(positional[0]).pow(toDouble(positional[1]))
                    "sin" -> sin(toDouble(positional.first()))
                    "cos" -> cos(toDouble(positional.first()))
                    "floor" -> floor(toDouble(positional.first())).toLong()
                    "ceil" -> ceil(toDouble(positional.first())).toLong()
                    else -> throw IllegalArgumentException("Unknown math.$method")
                }
                "random" -> return when (method) {
                    "randint" -> {
                        val a = toLong(positional[0]).toInt()
                        val b = toLong(positional[1]).toInt()
                        Random.nextInt(a, b + 1).toLong()
                    }
                    "random" -> Random.nextDouble()
                    "choice" -> {
                        val list = toIterable(positional.first())
                        if (list.isEmpty()) null else list[Random.nextInt(list.size)]
                    }
                    else -> throw IllegalArgumentException("Unknown random.$method")
                }
                "hashlib" -> return when (method) {
                    "sha256" -> sha256(positional.firstOrNull()?.toString().orEmpty())
                    "sha512" -> sha512(positional.firstOrNull()?.toString().orEmpty())
                    "md5" -> md5(positional.firstOrNull()?.toString().orEmpty())
                    else -> throw IllegalArgumentException("Unknown hashlib.$method")
                }
                "base64" -> return when (method) {
                    "b64encode" -> Base64.encodeToString(
                        positional.firstOrNull()?.toString().orEmpty().toByteArray(Charsets.UTF_8),
                        Base64.NO_WRAP
                    )
                    "b64decode" -> String(
                        Base64.decode(positional.firstOrNull()?.toString().orEmpty(), Base64.DEFAULT),
                        Charsets.UTF_8
                    )
                    else -> throw IllegalArgumentException("Unknown base64.$method")
                }
                "json" -> return when (method) {
                    "dumps" -> toJsonValue(positional.firstOrNull()).toString()
                    "loads" -> fromJsonString(positional.firstOrNull()?.toString().orEmpty())
                    else -> throw IllegalArgumentException("Unknown json.$method")
                }
                "dz" -> return when (method) {
                    "banner" -> {
                        onPrint("\u001B[38;5;51m╔══════════════════════════════════════╗\u001B[0m", TerminalLineKind.SYSTEM)
                        onPrint("\u001B[38;5;51m║   DZ TEAM STUDIO · RUNTIME ENGINE    ║\u001B[0m", TerminalLineKind.SYSTEM)
                        onPrint("\u001B[38;5;51m╚══════════════════════════════════════╝\u001B[0m", TerminalLineKind.SYSTEM)
                        null
                    }
                    "sysinfo" -> {
                        printSysInfo()
                        null
                    }
                    "keygen" -> generateAccessKey(positional.firstOrNull()?.toString()?.uppercase(Locale.US) ?: "DZ")
                    else -> throw IllegalArgumentException("Unknown dz.$method")
                }
                else -> {
                    val target = evalExpr(receiver, scope)
                    return invokeInstanceMethod(target, method, positional)
                }
            }
        }

        // User-defined functions
        functions[callee]?.let { fn ->
            val localScope = LinkedHashMap(globals)
            fn.params.forEachIndexed { i, pName ->
                localScope[pName] = positional.getOrNull(i)
            }
            return try {
                executeBlock(fn.body, localScope, maxSteps = 10_000)
                null
            } catch (r: ReturnSignal) {
                r.value
            }
        }

        // Built-in functions
        return when (callee) {
            "print" -> {
                val sep = named["sep"]?.toString() ?: " "
                val text = positional.joinToString(sep) { formatOutput(it) }
                onPrint(text, TerminalLineKind.OUTPUT)
                null
            }
            "input" -> {
                val prompt = positional.firstOrNull()?.toString() ?: "Input:"
                onPrint("\u001B[38;5;220m[stdin]\u001B[0m $prompt", TerminalLineKind.WARNING)
                onRequestInput(prompt)
            }
            "len" -> when (val x = positional.firstOrNull()) {
                is String -> x.length.toLong()
                is Collection<*> -> x.size.toLong()
                is Map<*, *> -> x.size.toLong()
                else -> 0L
            }
            "str" -> formatOutput(positional.firstOrNull())
            "int" -> when (val x = positional.firstOrNull()) {
                is Number -> x.toLong()
                is Boolean -> if (x) 1L else 0L
                else -> x?.toString()?.trim()?.toLongOrNull()
                    ?: throw IllegalArgumentException("Cannot convert '$x' to int")
            }
            "float" -> toDouble(positional.firstOrNull())
            "bool" -> isTruthy(positional.firstOrNull())
            "list" -> toIterable(positional.firstOrNull()).toMutableList()
            "range" -> {
                val (start, stop, step) = when (positional.size) {
                    1 -> Triple(0L, toLong(positional[0]), 1L)
                    2 -> Triple(toLong(positional[0]), toLong(positional[1]), 1L)
                    else -> Triple(toLong(positional[0]), toLong(positional[1]), toLong(positional[2]))
                }
                val result = mutableListOf<Any?>()
                if (step > 0) {
                    var i = start
                    while (i < stop && result.size < 5_000) {
                        result.add(i)
                        i += step
                    }
                } else if (step < 0) {
                    var i = start
                    while (i > stop && result.size < 5_000) {
                        result.add(i)
                        i += step
                    }
                }
                result
            }
            "sum" -> toIterable(positional.firstOrNull()).sumOf { toDouble(it) }.let {
                if (it % 1.0 == 0.0) it.toLong() else it
            }
            "min" -> {
                val items = if (positional.size == 1 && positional[0] is Iterable<*>) toIterable(positional[0]) else positional
                items.minByOrNull { toDouble(it) }
            }
            "max" -> {
                val items = if (positional.size == 1 && positional[0] is Iterable<*>) toIterable(positional[0]) else positional
                items.maxByOrNull { toDouble(it) }
            }
            "abs" -> {
                val v = positional.firstOrNull()
                if (v is Double) abs(v) else abs(toLong(v))
            }
            "round" -> {
                val num = toDouble(positional.firstOrNull())
                val digits = positional.getOrNull(1)?.let { toLong(it).toInt() } ?: 0
                if (digits <= 0) num.roundToLong() else {
                    val factor = 10.0.pow(digits)
                    (num * factor).roundToLong() / factor
                }
            }
            "sorted" -> toIterable(positional.firstOrNull()).sortedBy { formatOutput(it) }.toMutableList()
            "enumerate" -> toIterable(positional.firstOrNull()).mapIndexed { idx, v -> mutableListOf<Any?>(idx.toLong(), v) }.toMutableList()
            "hex" -> "0x" + toLong(positional.firstOrNull()).toString(16)
            "bin" -> "0b" + toLong(positional.firstOrNull()).toString(2)
            "type" -> when (positional.firstOrNull()) {
                null -> "<class 'NoneType'>"
                is Boolean -> "<class 'bool'>"
                is Long, is Int -> "<class 'int'>"
                is Double, is Float -> "<class 'float'>"
                is String -> "<class 'str'>"
                is List<*> -> "<class 'list'>"
                is Map<*, *> -> "<class 'dict'>"
                else -> "<class 'object'>"
            }
            else -> throw IllegalArgumentException("Unknown function '$callee'")
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun invokeInstanceMethod(target: Any?, method: String, args: List<Any?>): Any? {
        return when (target) {
            is String -> when (method) {
                "upper" -> target.uppercase(Locale.US)
                "lower" -> target.lowercase(Locale.US)
                "strip" -> target.trim()
                "split" -> {
                    val sep = args.firstOrNull()?.toString()
                    if (sep == null) target.trim().split(Regex("\\s+")).toMutableList()
                    else target.split(sep).toMutableList()
                }
                "replace" -> target.replace(args[0].toString(), args[1].toString())
                "join" -> toIterable(args.firstOrNull()).joinToString(target) { formatOutput(it) }
                "startswith" -> target.startsWith(args[0].toString())
                "endswith" -> target.endsWith(args[0].toString())
                else -> throw IllegalArgumentException("String has no method '$method'")
            }
            is MutableList<*> -> {
                val list = target as MutableList<Any?>
                when (method) {
                    "append" -> { list.add(args.firstOrNull()); null }
                    "pop" -> if (list.isNotEmpty()) list.removeAt(list.lastIndex) else null
                    "clear" -> { list.clear(); null }
                    else -> throw IllegalArgumentException("List has no method '$method'")
                }
            }
            is Map<*, *> -> when (method) {
                "get" -> target[args.firstOrNull()] ?: args.getOrNull(1)
                "keys" -> target.keys.toMutableList()
                "values" -> target.values.toMutableList()
                else -> throw IllegalArgumentException("Dict has no method '$method'")
            }
            else -> throw IllegalArgumentException("Cannot call .$method on $target")
        }
    }

    private suspend fun evalFString(template: String, scope: MutableMap<String, Any?>): String {
        val sb = StringBuilder()
        var i = 0
        while (i < template.length) {
            val ch = template[i]
            if (ch == '{') {
                val end = template.indexOf('}', i + 1)
                if (end > i) {
                    val inner = template.substring(i + 1, end)
                    sb.append(formatOutput(evalExpr(inner, scope)))
                    i = end + 1
                    continue
                }
            }
            sb.append(ch)
            i++
        }
        return unescapeString(sb.toString())
    }

    private fun unescapeString(s: String): String {
        return s.replace("\\n", "\n")
            .replace("\\t", "\t")
            .replace("\\r", "\r")
            .replace("\\\"", "\"")
            .replace("\\'", "'")
            .replace("\\x1b", "\u001B")
            .replace("\\033", "\u001B")
            .replace("\\u001b", "\u001B")
            .replace("\\u001B", "\u001B")
            .replace("\\\\", "\\")
    }

    private fun printSysInfo() {
        onPrint("\u001B[38;5;51m[DZ Team Engine · Runtime Info]\u001B[0m", TerminalLineKind.SYSTEM)
        onPrint("  Studio     : DZ Team Python & Vault Studio v2.0", TerminalLineKind.OUTPUT)
        onPrint("  Device     : ${Build.MANUFACTURER} ${Build.MODEL}", TerminalLineKind.OUTPUT)
        onPrint("  Android    : API ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})", TerminalLineKind.OUTPUT)
        onPrint("  ABIs       : ${Build.SUPPORTED_ABIS.joinToString(", ")}", TerminalLineKind.OUTPUT)
        onPrint("  Crypto     : AES-256-GCM / PBKDF2-HMAC-SHA256 (200k)", TerminalLineKind.OUTPUT)
    }

    private fun printModules() {
        onPrint("\u001B[38;5;51m[Built-in Runtime Modules]\u001B[0m", TerminalLineKind.SYSTEM)
        onPrint("  math, time, random, hashlib, base64, json, dz", TerminalLineKind.OUTPUT)
    }

    private fun generateAccessKey(prefix: String): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        fun block() = (1..4).map { chars[secureRandom.nextInt(chars.length)] }.joinToString("")
        return "$prefix-${block()}-${block()}-${block()}"
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun sha512(input: String): String =
        MessageDigest.getInstance("SHA-512").digest(input.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun md5(input: String): String =
        MessageDigest.getInstance("MD5").digest(input.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun formatOutput(value: Any?): String = when (value) {
        null -> "None"
        true -> "True"
        false -> "False"
        is List<*> -> "[" + value.joinToString(", ") { formatRepr(it) } + "]"
        is Map<*, *> -> "{" + value.entries.joinToString(", ") { "${formatRepr(it.key)}: ${formatRepr(it.value)}" } + "}"
        else -> value.toString()
    }

    private fun formatRepr(value: Any?): String = when (value) {
        is String -> "'$value'"
        else -> formatOutput(value)
    }

    private fun toJsonValue(v: Any?): Any = when (v) {
        null -> JSONObject.NULL
        is Map<*, *> -> JSONObject().apply { v.forEach { (k, valItem) -> put(k.toString(), toJsonValue(valItem)) } }
        is List<*> -> JSONArray().apply { v.forEach { put(toJsonValue(it)) } }
        else -> v
    }

    private fun fromJsonString(raw: String): Any? {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("{") -> jsonObjToMap(JSONObject(trimmed))
            trimmed.startsWith("[") -> jsonArrToList(JSONArray(trimmed))
            else -> trimmed
        }
    }

    private fun jsonObjToMap(obj: JSONObject): MutableMap<Any?, Any?> {
        val map = linkedMapOf<Any?, Any?>()
        obj.keys().forEach { k ->
            map[k] = when (val v = obj.get(k)) {
                JSONObject.NULL -> null
                is JSONObject -> jsonObjToMap(v)
                is JSONArray -> jsonArrToList(v)
                is Int -> v.toLong()
                else -> v
            }
        }
        return map
    }

    private fun jsonArrToList(arr: JSONArray): MutableList<Any?> {
        return (0 until arr.length()).map { i ->
            when (val v = arr.get(i)) {
                JSONObject.NULL -> null
                is JSONObject -> jsonObjToMap(v)
                is JSONArray -> jsonArrToList(v)
                is Int -> v.toLong()
                else -> v
            }
        }.toMutableList()
    }

    private fun isTruthy(v: Any?): Boolean = when (v) {
        null -> false
        is Boolean -> v
        is Number -> v.toDouble() != 0.0
        is String -> v.isNotEmpty()
        is Collection<*> -> v.isNotEmpty()
        is Map<*, *> -> v.isNotEmpty()
        else -> true
    }

    private fun toLong(v: Any?): Long = when (v) {
        is Long -> v
        is Int -> v.toLong()
        is Double -> v.toLong()
        is String -> v.toLong()
        else -> throw IllegalArgumentException("Expected integer, got $v")
    }

    private fun toDouble(v: Any?): Double = when (v) {
        is Number -> v.toDouble()
        is String -> v.toDouble()
        else -> throw IllegalArgumentException("Expected number, got $v")
    }

    private fun toIterable(v: Any?): List<Any?> = when (v) {
        is List<*> -> v
        is String -> v.map { it.toString() }
        is Map<*, *> -> v.keys.toList()
        else -> throw IllegalArgumentException("Object is not iterable: $v")
    }

    private fun indexInto(target: Any?, index: Any?): Any? = when (target) {
        is List<*> -> {
            val i = toLong(index).toInt()
            val resolved = if (i < 0) target.size + i else i
            target[resolved]
        }
        is Map<*, *> -> target[index]
        is String -> {
            val i = toLong(index).toInt()
            val resolved = if (i < 0) target.length + i else i
            target[resolved].toString()
        }
        else -> throw IllegalArgumentException("Object is not subscriptable")
    }

    private fun addValues(a: Any?, b: Any?): Any = when {
        a is String || b is String -> formatOutput(a) + formatOutput(b)
        a is List<*> && b is List<*> -> (a + b).toMutableList()
        a is Double || b is Double -> toDouble(a) + toDouble(b)
        else -> toLong(a) + toLong(b)
    }

    private fun subValues(a: Any?, b: Any?): Any =
        if (a is Double || b is Double) toDouble(a) - toDouble(b) else toLong(a) - toLong(b)

    private fun mulValues(a: Any?, b: Any?): Any = when {
        a is String && b is Number -> a.repeat(toLong(b).toInt().coerceIn(0, 500))
        a is Double || b is Double -> toDouble(a) * toDouble(b)
        else -> toLong(a) * toLong(b)
    }

    private fun divValues(a: Any?, b: Any?): Double {
        val denom = toDouble(b)
        if (denom == 0.0) throw ArithmeticException("Division by zero")
        return toDouble(a) / denom
    }

    private fun floorDivValues(a: Any?, b: Any?): Long {
        val denom = toLong(b)
        if (denom == 0L) throw ArithmeticException("Division by zero")
        return Math.floorDiv(toLong(a), denom)
    }

    private fun modValues(a: Any?, b: Any?): Long {
        val denom = toLong(b)
        if (denom == 0L) throw ArithmeticException("Modulo by zero")
        return Math.floorMod(toLong(a), denom)
    }

    private fun compareValues(a: Any?, b: Any?, op: String): Boolean {
        return when (op) {
            "==" -> a == b || (a is Number && b is Number && a.toDouble() == b.toDouble())
            "!=" -> !(a == b || (a is Number && b is Number && a.toDouble() == b.toDouble()))
            ">" -> toDouble(a) > toDouble(b)
            "<" -> toDouble(a) < toDouble(b)
            ">=" -> toDouble(a) >= toDouble(b)
            "<=" -> toDouble(a) <= toDouble(b)
            " in " -> when (b) {
                is String -> b.contains(formatOutput(a))
                is Collection<*> -> b.contains(a)
                is Map<*, *> -> b.containsKey(a)
                else -> false
            }
            else -> false
        }
    }

    private fun matchingOuterParen(expr: String): Boolean {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in expr.indices) {
            val ch = expr[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble -> {
                    if (ch == '(') depth++
                    else if (ch == ')') {
                        depth--
                        if (depth == 0 && i < expr.lastIndex) return false
                    }
                }
            }
        }
        return depth == 0
    }

    private fun findMatchingOpenParen(expr: String): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in expr.lastIndex downTo 0) {
            val ch = expr[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble -> {
                    if (ch == ')') depth++
                    else if (ch == '(') {
                        depth--
                        if (depth == 0) return i
                    }
                }
            }
        }
        return -1
    }

    private fun findMatchingOpenBracket(expr: String): Int {
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in expr.lastIndex downTo 0) {
            val ch = expr[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble -> {
                    if (ch == ']') depth++
                    else if (ch == '[') {
                        depth--
                        if (depth == 0) return i
                    }
                }
            }
        }
        return -1
    }

    private fun splitTopLevelArgs(raw: String): List<String> {
        val args = mutableListOf<String>()
        var start = 0
        var depth = 0
        var inSingle = false
        var inDouble = false
        for (i in raw.indices) {
            val ch = raw[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble -> {
                    if (ch in listOf('(', '[', '{')) depth++
                    else if (ch in listOf(')', ']', '}')) depth--
                    else if (ch == ',' && depth == 0) {
                        args.add(raw.substring(start, i).trim())
                        start = i + 1
                    }
                }
            }
        }
        val tail = raw.substring(start).trim()
        if (tail.isNotEmpty()) args.add(tail)
        return args
    }

    private fun findTopLevelKeyword(expr: String, keyword: String): Int? {
        val idx = findTopLevelToken(expr, keyword)
        return if (idx >= 0) idx else null
    }

    private fun findTopLevelComparison(expr: String, op: String): Int? {
        var inSingle = false
        var inDouble = false
        var depth = 0
        for (i in 0..(expr.length - op.length)) {
            val ch = expr[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble -> {
                    if (ch in listOf('(', '[', '{')) depth++
                    else if (ch in listOf(')', ']', '}')) depth--
                    if (depth == 0 && expr.startsWith(op, i)) {
                        if ((op == ">" || op == "<") && expr.getOrNull(i + 1) == '=') continue
                        return i
                    }
                }
            }
        }
        return null
    }

    private fun findTopLevelLastPlusMinus(expr: String): Pair<Int, Char>? {
        var inSingle = false
        var inDouble = false
        var depth = 0
        for (i in expr.lastIndex downTo 1) {
            val ch = expr[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble -> {
                    if (ch in listOf(')', ']', '}')) depth++
                    else if (ch in listOf('(', '[', '{')) depth--
                    else if (depth == 0 && (ch == '+' || ch == '-')) {
                        val prevNonSpace = expr.substring(0, i).trimEnd().lastOrNull()
                        if (prevNonSpace != null && prevNonSpace !in listOf('+', '-', '*', '/', '=', '(', '[', ',')) {
                            return i to ch
                        }
                    }
                }
            }
        }
        return null
    }

    private fun findTopLevelLastMulDiv(expr: String): Pair<Int, String>? {
        var inSingle = false
        var inDouble = false
        var depth = 0
        for (i in expr.lastIndex downTo 1) {
            val ch = expr[i]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                !inSingle && !inDouble -> {
                    if (ch in listOf(')', ']', '}')) depth++
                    else if (ch in listOf('(', '[', '{')) depth--
                    else if (depth == 0) {
                        if (ch == '/' && expr.getOrNull(i - 1) == '/') return (i - 1) to "//"
                        if (ch == '*' && expr.getOrNull(i - 1) != '*' && expr.getOrNull(i + 1) != '*') return i to "*"
                        if (ch == '/' && expr.getOrNull(i - 1) != '/' && expr.getOrNull(i + 1) != '/') return i to "/"
                        if (ch == '%') return i to "%"
                    }
                }
            }
        }
        return null
    }
}
