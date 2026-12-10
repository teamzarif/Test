package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalDzAccent = staticCompositionLocalOf { DzAccentPreset.CYAN }

val DzShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun DzTeamTheme(
    accentPreset: DzAccentPreset = DzAccentPreset.CYAN,
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = accentPreset.primary,
        onPrimary = DzPalette.ObsidianCanvas,
        primaryContainer = accentPreset.glowContainer,
        onPrimaryContainer = accentPreset.primary,
        secondary = accentPreset.secondary,
        onSecondary = DzPalette.ObsidianCanvas,
        secondaryContainer = DzPalette.GlassSurfaceBright,
        onSecondaryContainer = DzPalette.TextPrimary,
        tertiary = accentPreset.tertiary,
        onTertiary = DzPalette.ObsidianCanvas,
        background = DzPalette.ObsidianCanvas,
        onBackground = DzPalette.TextPrimary,
        surface = DzPalette.SlateElevated,
        onSurface = DzPalette.TextPrimary,
        surfaceVariant = DzPalette.GlassSurface,
        onSurfaceVariant = DzPalette.TextSecondary,
        surfaceContainerLowest = DzPalette.TerminalCanvas,
        surfaceContainerLow = DzPalette.SlateElevated,
        surfaceContainer = DzPalette.GlassSurface,
        surfaceContainerHigh = DzPalette.GlassSurfaceBright,
        outline = DzPalette.HairlineBorder,
        outlineVariant = DzPalette.HairlineBorder.copy(alpha = 0.6f),
        error = DzPalette.ErrorRose,
        onError = DzPalette.TextPrimary,
    )

    CompositionLocalProvider(LocalDzAccent provides accentPreset) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DzTypography,
            shapes = DzShapes,
            content = content
        )
    }
}
