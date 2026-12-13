package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromKey(raw: String?): ThemeMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

@Immutable
data class ChimexGlassPalette(
    val glassSurface: Color,
    val glassSurfaceStrong: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val ambientGlowPrimary: Color,
    val ambientGlowSecondary: Color,
    val accentGradientStart: Color,
    val accentGradientEnd: Color,
    val navBarSurface: Color,
    val isDark: Boolean
)

val LocalChimexGlassPalette = staticCompositionLocalOf {
    ChimexGlassPalette(
        glassSurface = MidnightGlass.copy(alpha = 0.72f),
        glassSurfaceStrong = ElevatedMidnight.copy(alpha = 0.86f),
        glassBorderTop = Color.White.copy(alpha = 0.24f),
        glassBorderBottom = Color.White.copy(alpha = 0.05f),
        ambientGlowPrimary = LuminousCyan.copy(alpha = 0.18f),
        ambientGlowSecondary = ElectricViolet.copy(alpha = 0.18f),
        accentGradientStart = LuminousCyan,
        accentGradientEnd = ElectricViolet,
        navBarSurface = MidnightGlass.copy(alpha = 0.84f),
        isDark = true
    )
}

private val ChimexDarkColorScheme = darkColorScheme(
    primary = LuminousCyan,
    onPrimary = ObsidianAbyss,
    primaryContainer = ElevatedMidnight,
    onPrimaryContainer = LuminousCyan,
    secondary = ElectricViolet,
    onSecondary = DarkTextPrimary,
    secondaryContainer = Color(0xFF251E4A),
    onSecondaryContainer = SoftViolet,
    tertiary = AuroraMint,
    onTertiary = ObsidianAbyss,
    background = ObsidianAbyss,
    onBackground = DarkTextPrimary,
    surface = MidnightGlass,
    onSurface = DarkTextPrimary,
    surfaceVariant = ElevatedMidnight,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    error = CoralAlert,
    onError = ObsidianAbyss
)

private val ChimexLightColorScheme = lightColorScheme(
    primary = DeepCyan,
    onPrimary = PureFrost,
    primaryContainer = SoftIceContainer,
    onPrimaryContainer = DeepCyan,
    secondary = RoyalIndigo,
    onSecondary = PureFrost,
    secondaryContainer = Color(0xFFEDE9FE),
    onSecondaryContainer = RoyalIndigo,
    tertiary = EmeraldMint,
    onTertiary = PureFrost,
    background = FrostCanvas,
    onBackground = LightTextPrimary,
    surface = PureFrost,
    onSurface = LightTextPrimary,
    surfaceVariant = SoftIceContainer,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    error = CrimsonAlert,
    onError = PureFrost
)

val ChimexShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun ChimexVoiceTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) ChimexDarkColorScheme else ChimexLightColorScheme

    val glassPalette = if (darkTheme) {
        ChimexGlassPalette(
            glassSurface = MidnightGlass.copy(alpha = 0.68f),
            glassSurfaceStrong = ElevatedMidnight.copy(alpha = 0.84f),
            glassBorderTop = Color.White.copy(alpha = 0.24f),
            glassBorderBottom = Color.White.copy(alpha = 0.05f),
            ambientGlowPrimary = LuminousCyan.copy(alpha = 0.18f),
            ambientGlowSecondary = ElectricViolet.copy(alpha = 0.20f),
            accentGradientStart = LuminousCyan,
            accentGradientEnd = ElectricViolet,
            navBarSurface = MidnightGlass.copy(alpha = 0.88f),
            isDark = true
        )
    } else {
        ChimexGlassPalette(
            glassSurface = PureFrost.copy(alpha = 0.78f),
            glassSurfaceStrong = PureFrost.copy(alpha = 0.92f),
            glassBorderTop = Color.White.copy(alpha = 0.95f),
            glassBorderBottom = DeepCyan.copy(alpha = 0.14f),
            ambientGlowPrimary = DeepCyan.copy(alpha = 0.12f),
            ambientGlowSecondary = RoyalIndigo.copy(alpha = 0.10f),
            accentGradientStart = DeepCyan,
            accentGradientEnd = RoyalIndigo,
            navBarSurface = PureFrost.copy(alpha = 0.90f),
            isDark = false
        )
    }

    CompositionLocalProvider(LocalChimexGlassPalette provides glassPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ChimexTypography,
            shapes = ChimexShapes,
            content = content
        )
    }
}
