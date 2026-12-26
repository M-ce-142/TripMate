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

@Immutable
data class TripMateExtendedColors(
    val owedText: Color,
    val owedContainer: Color,
    val oweText: Color,
    val oweContainer: Color,
    val sampleText: Color,
    val sampleContainer: Color,
    val subtleBorder: Color,
    val heroStart: Color,
    val heroEnd: Color,
)

private val LightExtendedColors = TripMateExtendedColors(
    owedText = Emerald700,
    owedContainer = Emerald50,
    oweText = Coral700,
    oweContainer = Coral100,
    sampleText = Amber700,
    sampleContainer = Amber100,
    subtleBorder = MistBorder,
    heroStart = Emerald800,
    heroEnd = Emerald600,
)

private val DarkExtendedColors = TripMateExtendedColors(
    owedText = Emerald400,
    owedContainer = Emerald900,
    oweText = Color(0xFFFF8C7C),
    oweContainer = CoralDarkContainer,
    sampleText = Color(0xFFFFCE6B),
    sampleContainer = AmberDarkContainer,
    subtleBorder = DarkBorder,
    heroStart = Emerald900,
    heroEnd = Emerald700,
)

val LocalTripMateColors = staticCompositionLocalOf { LightExtendedColors }

private val LightColorScheme = lightColorScheme(
    primary = Emerald700,
    onPrimary = PureWhite,
    primaryContainer = Emerald100,
    onPrimaryContainer = Emerald950,
    secondary = Emerald600,
    onSecondary = PureWhite,
    secondaryContainer = Emerald50,
    onSecondaryContainer = Emerald900,
    tertiary = Teal700,
    onTertiary = PureWhite,
    background = MistSurface,
    onBackground = Ink950,
    surface = PureWhite,
    onSurface = Ink950,
    surfaceVariant = Color(0xFFE9F0EC),
    onSurfaceVariant = Ink600,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = Color(0xFFF9FCFA),
    surfaceContainer = Color(0xFFF0F5F2),
    surfaceContainerHigh = Color(0xFFE7EFEA),
    surfaceContainerHighest = Color(0xFFDCE7E1),
    outline = Color(0xFF9EB3AA),
    outlineVariant = MistBorder,
    error = Coral700,
    onError = PureWhite,
    errorContainer = Coral100,
    onErrorContainer = Color(0xFF69150B),
)

private val DarkColorScheme = darkColorScheme(
    primary = Emerald400,
    onPrimary = Emerald950,
    primaryContainer = Emerald800,
    onPrimaryContainer = Emerald100,
    secondary = Emerald500,
    onSecondary = Emerald950,
    secondaryContainer = DarkSurfaceHigh,
    onSecondaryContainer = Emerald200,
    tertiary = Color(0xFF6BD4D8),
    onTertiary = Color(0xFF023133),
    background = DarkCanvas,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = DarkOnSurfaceMuted,
    surfaceContainerLowest = Color(0xFF09110E),
    surfaceContainerLow = DarkSurface,
    surfaceContainer = Color(0xFF172620),
    surfaceContainerHigh = Color(0xFF1E3028),
    surfaceContainerHighest = Color(0xFF253B32),
    outline = Color(0xFF536C62),
    outlineVariant = DarkBorder,
    error = Color(0xFFFF8C7C),
    onError = Color(0xFF5C1108),
    errorContainer = CoralDarkContainer,
    onErrorContainer = Color(0xFFFFD8D2),
)

val TripMateShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

enum class ThemePreference { SYSTEM, LIGHT, DARK }

@Composable
fun TripMateTheme(
    themePreference: ThemePreference = ThemePreference.LIGHT,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themePreference) {
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalTripMateColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TripMateTypography,
            shapes = TripMateShapes,
            content = content,
        )
    }
}

object TripMateThemeTokens {
    val colors: TripMateExtendedColors
        @Composable get() = LocalTripMateColors.current
}
