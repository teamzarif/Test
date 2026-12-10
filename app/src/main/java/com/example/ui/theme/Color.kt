package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class DzAccentPreset(
    val displayName: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val glowContainer: Color,
) {
    CYAN(
        displayName = "Cyan Pulse",
        primary = Color(0xFF22D3EE),
        secondary = Color(0xFF10B981),
        tertiary = Color(0xFFF59E0B),
        glowContainer = Color(0xFF0E3A4A),
    ),
    EMERALD(
        displayName = "Emerald Matrix",
        primary = Color(0xFF10B981),
        secondary = Color(0xFF22D3EE),
        tertiary = Color(0xFF38BDF8),
        glowContainer = Color(0xFF0B3B2E),
    ),
    GOLD(
        displayName = "Royal Gold",
        primary = Color(0xFFF59E0B),
        secondary = Color(0xFF22D3EE),
        tertiary = Color(0xFF10B981),
        glowContainer = Color(0xFF422C0A),
    ),
    CRIMSON(
        displayName = "Crimson Core",
        primary = Color(0xFFF43F5E),
        secondary = Color(0xFFFB923C),
        tertiary = Color(0xFF22D3EE),
        glowContainer = Color(0xFF461221),
    )
}

object DzPalette {
    val ObsidianCanvas = Color(0xFF070B12)
    val SlateElevated = Color(0xFF0D131F)
    val GlassSurface = Color(0xFF131C2B)
    val GlassSurfaceBright = Color(0xFF1A2538)
    val HairlineBorder = Color(0xFF233147)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
    val TerminalCanvas = Color(0xFF05080E)
    val SuccessGreen = Color(0xFF22C55E)
    val WarningAmber = Color(0xFFF59E0B)
    val ErrorRose = Color(0xFFF43F5E)
}
