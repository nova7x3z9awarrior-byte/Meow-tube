package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemePreference {
    DARK, LIGHT, SYSTEM
}

private val NewTubeDarkColorScheme = darkColorScheme(
    primary = SignalCoral,
    onPrimary = Color.White,
    primaryContainer = SignalCoralContainer,
    onPrimaryContainer = Color(0xFFFFDADA),
    secondary = SponsorEmerald,
    onSecondary = Color(0xFF002117),
    secondaryContainer = SponsorEmeraldContainer,
    onSecondaryContainer = Color(0xFF9DF7DE),
    tertiary = DeArrowGold,
    onTertiary = Color(0xFF281800),
    background = ObsidianBg,
    onBackground = ObsidianOnSurface,
    surface = ObsidianSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = ObsidianOnSurfaceMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF222836)
)

private val NewTubeLightColorScheme = lightColorScheme(
    primary = SignalCoralDark,
    onPrimary = Color.White,
    primaryContainer = SignalCoralLightContainer,
    onPrimaryContainer = Color(0xFF410006),
    secondary = Color(0xFF008A68),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAEA),
    onSecondaryContainer = Color(0xFF00281D),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    background = PaperBg,
    onBackground = PaperOnSurface,
    surface = PaperSurface,
    onSurface = PaperOnSurface,
    surfaceVariant = PaperSurfaceElevated,
    onSurfaceVariant = PaperOnSurfaceMuted,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperBg,
    surfaceContainer = PaperSurfaceElevated,
    surfaceContainerHigh = Color(0xFFE2E6F0),
    outline = PaperOutline,
    outlineVariant = Color(0xFFE6EBF3)
)

val NewTubeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NewTubeTheme(
    themePreference: ThemePreference = ThemePreference.DARK,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (darkTheme) NewTubeDarkColorScheme else NewTubeLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = NewTubeTypography,
        shapes = NewTubeShapes,
        content = content
    )
}
