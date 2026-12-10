package com.example

import com.example.engine.AnsiParser
import com.example.engine.DzScriptEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun `script engine executes loops and user functions`() = runTest {
        val lines = mutableListOf<String>()
        val engine = DzScriptEngine(
            onPrint = { msg, _ -> lines.add(AnsiParser.stripAnsi(msg)) },
            onRequestInput = { "Operator" },
            onClear = { lines.clear() }
        )
        val script = """
            def add(a, b):
                return a + b
            total = 0
            for i in range(1, 5):
                total += i
            print("sum=", add(total, 10))
        """.trimIndent()
        engine.runScript(script)
        assertEquals(listOf("sum= 20"), lines)
    }

    @Test
    fun `ansi parser strips escape sequences cleanly`() {
        val raw = "\u001B[38;5;51mDZ Team\u001B[0m Ready"
        assertEquals("DZ Team Ready", AnsiParser.stripAnsi(raw))
        val annotated = AnsiParser.parse(raw)
        assertTrue(annotated.spanStyles.isNotEmpty())
        assertEquals("DZ Team Ready", annotated.text)
    }
}
