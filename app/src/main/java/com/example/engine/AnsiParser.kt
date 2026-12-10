package com.example.engine

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.example.ui.theme.DzPalette

enum class TerminalLineKind {
    OUTPUT,
    SYSTEM,
    INPUT,
    SUCCESS,
    WARNING,
    ERROR
}

data class TerminalLine(
    val id: Long,
    val timestamp: String,
    val rawText: String,
    val kind: TerminalLineKind = TerminalLineKind.OUTPUT
)

object AnsiParser {

    private val ansiRegex = Regex("\u001B\\[([0-9;]*)m")

    private val standardColors = mapOf(
        30 to Color(0xFF334155),
        31 to Color(0xFFF43F5E),
        32 to Color(0xFF22C55E),
        33 to Color(0xFFF59E0B),
        34 to Color(0xFF38BDF8),
        35 to Color(0xFFC084FC),
        36 to Color(0xFF22D3EE),
        37 to Color(0xFFE2E8F0),
        90 to Color(0xFF64748B),
        91 to Color(0xFFFB7185),
        92 to Color(0xFF4ADE80),
        93 to Color(0xFFFBBF24),
        94 to Color(0xFF60A5FA),
        95 to Color(0xFFD8B4FE),
        96 to Color(0xFF67E8F9),
        97 to Color(0xFFF8FAFC)
    )

    fun stripAnsi(input: String): String = ansiRegex.replace(input, "")

    fun parse(input: String, defaultColor: Color = DzPalette.TextPrimary): AnnotatedString {
        if (!input.contains('\u001B')) {
            return AnnotatedString(input)
        }
        return buildAnnotatedString {
            var currentColor = defaultColor
            var isBold = false
            var isDim = false
            var isItalic = false
            var isUnderline = false
            var lastIndex = 0

            for (match in ansiRegex.findAll(input)) {
                val range = match.range
                if (range.first > lastIndex) {
                    val segment = input.substring(lastIndex, range.first)
                    pushStyle(
                        SpanStyle(
                            color = if (isDim) currentColor.copy(alpha = 0.62f) else currentColor,
                            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (isItalic) FontStyle.Italic else FontStyle.Normal,
                            textDecoration = if (isUnderline) TextDecoration.Underline else TextDecoration.None
                        )
                    )
                    append(segment)
                    pop()
                }
                val codesStr = match.groupValues[1]
                val codes = if (codesStr.isEmpty()) listOf(0) else codesStr.split(';').mapNotNull { it.toIntOrNull() }
                var idx = 0
                while (idx < codes.size) {
                    when (val code = codes[idx]) {
                        0 -> {
                            currentColor = defaultColor
                            isBold = false
                            isDim = false
                            isItalic = false
                            isUnderline = false
                        }
                        1 -> isBold = true
                        2 -> isDim = true
                        3 -> isItalic = true
                        4 -> isUnderline = true
                        22 -> {
                            isBold = false
                            isDim = false
                        }
                        23 -> isItalic = false
                        24 -> isUnderline = false
                        39 -> currentColor = defaultColor
                        38 -> {
                            if (idx + 2 < codes.size && codes[idx + 1] == 5) {
                                currentColor = xterm256Color(codes[idx + 2])
                                idx += 2
                            } else if (idx + 4 < codes.size && codes[idx + 1] == 2) {
                                val r = codes[idx + 2].coerceIn(0, 255)
                                val g = codes[idx + 3].coerceIn(0, 255)
                                val b = codes[idx + 4].coerceIn(0, 255)
                                currentColor = Color(r, g, b)
                                idx += 4
                            }
                        }
                        else -> standardColors[code]?.let { currentColor = it }
                    }
                    idx++
                }
                lastIndex = range.last + 1
            }

            if (lastIndex < input.length) {
                pushStyle(
                    SpanStyle(
                        color = if (isDim) currentColor.copy(alpha = 0.62f) else currentColor,
                        fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (isItalic) FontStyle.Italic else FontStyle.Normal,
                        textDecoration = if (isUnderline) TextDecoration.Underline else TextDecoration.None
                    )
                )
                append(input.substring(lastIndex))
                pop()
            }
        }
    }

    private fun xterm256Color(code: Int): Color {
        return when {
            code in 0..15 -> {
                val base = listOf(
                    0xFF0F172A, 0xFFEF4444, 0xFF22C55E, 0xFFEAB308,
                    0xFF3B82F6, 0xFFA855F7, 0xFF06B6D4, 0xFFE2E8F0,
                    0xFF64748B, 0xFFF87171, 0xFF4ADE80, 0xFFFACC15,
                    0xFF60A5FA, 0xFFC084FC, 0xFF22D3EE, 0xFFFFFFFF
                )
                Color(base[code])
            }
            code in 16..231 -> {
                val c = code - 16
                val r = (c / 36) * 51
                val g = ((c % 36) / 6) * 51
                val b = (c % 6) * 51
                Color(
                    red = if (r == 0) 0 else r + 40.coerceAtMost(255 - r),
                    green = if (g == 0) 0 else g + 40.coerceAtMost(255 - g),
                    blue = if (b == 0) 0 else b + 40.coerceAtMost(255 - b)
                )
            }
            code in 232..255 -> {
                val gray = (code - 232) * 10 + 8
                Color(gray, gray, gray)
            }
            else -> DzPalette.TextPrimary
        }
    }
}
