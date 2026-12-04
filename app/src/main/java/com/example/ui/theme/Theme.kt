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

private val MamoDarkColorScheme = darkColorScheme(
    primary = CyanAccent,
    onPrimary = DeepNavy,
    primaryContainer = MidnightElevated,
    onPrimaryContainer = CyanGlow,
    secondary = SubtleSilver,
    onSecondary = DeepNavy,
    secondaryContainer = MidnightBlue,
    onSecondaryContainer = CrispWhite,
    tertiary = CyanGlow,
    onTertiary = DeepNavy,
    background = DeepNavy,
    onBackground = CrispWhite,
    surface = MidnightBlue,
    onSurface = CrispWhite,
    surfaceVariant = MidnightElevated,
    onSurfaceVariant = SubtleSilver,
    surfaceContainerLowest = DeepNavy,
    surfaceContainerLow = Color(0xFF14223B),
    surfaceContainer = MidnightBlue,
    surfaceContainerHigh = MidnightElevated,
    surfaceContainerHighest = Color(0xFF243B61),
    outline = DarkBorder,
    outlineVariant = Color(0xFF1F304D),
    error = CoralError,
    onError = CrispWhite,
    errorContainer = CoralContainerDark,
    onErrorContainer = CrispWhite
)

private val MamoLightColorScheme = lightColorScheme(
    primary = DeepNavy,
    onPrimary = CrispWhite,
    primaryContainer = Color(0xFFD6F4F9),
    onPrimaryContainer = DeepNavy,
    secondary = CyanDeep,
    onSecondary = CrispWhite,
    secondaryContainer = SoftGray,
    onSecondaryContainer = DeepNavy,
    tertiary = CyanAccent,
    onTertiary = DeepNavy,
    background = SoftGray,
    onBackground = DeepNavy,
    surface = CrispWhite,
    onSurface = DeepNavy,
    surfaceVariant = SoftGray,
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = CrispWhite,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = SoftGray,
    surfaceContainerHigh = Color(0xFFEBF0F5),
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = LightBorder,
    outlineVariant = Color(0xFFE8EDF3),
    error = CoralError,
    onError = CrispWhite,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val MamoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

@Composable
fun MamoTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (isDark) MamoDarkColorScheme else MamoLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MamoTypography,
        shapes = MamoShapes,
        content = content
    )
}
