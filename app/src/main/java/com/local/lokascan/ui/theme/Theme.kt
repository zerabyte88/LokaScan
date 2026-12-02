package com.local.lokascan.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.lokascan.AppThemeMode

// Warm Light ramp (paper and ink)
private val WarmLightBackground = Color(0xFFF7F4EE)
private val WarmLightCard = Color(0xFFFDFBF7)
private val WarmLightRaised = Color(0xFFEFE9DF)
private val WarmLightText = Color(0xFF1F1B16)
private val WarmLightSecondary = Color(0xFF5E554A)
private val WarmLightMuted = Color(0xFF7B7266)
private val WarmLightAccent = Color(0xFF2F5D50)
private val WarmLightOnAccent = Color(0xFFFDFBF7)
private val WarmLightAccentContainer = Color(0xFFE4EDE9)
private val WarmLightOnAccentContainer = Color(0xFF1F4037)
private val WarmLightPositive = Color(0xFF16A34A)
private val WarmLightNegative = Color(0xFFDC2626)
private val WarmLightErrorContainer = Color(0xFFFBEAE9)
private val WarmLightOnErrorContainer = Color(0xFF991B1B)

// Warm Dark ramp (paper and ink at night)
private val WarmDarkBackground = Color(0xFF161513)
private val WarmDarkCard = Color(0xFF1C1A18)
private val WarmDarkRaised = Color(0xFF262421)
private val WarmDarkText = Color(0xFFEFE9DE)
private val WarmDarkSecondary = Color(0xFFAAA398)
private val WarmDarkMuted = Color(0xFF8A847A)
private val WarmDarkAccent = Color(0xFF6EB8A1)
private val WarmDarkOnAccent = Color(0xFF161513)
private val WarmDarkAccentContainer = Color(0xFF1E332C)
private val WarmDarkOnAccentContainer = Color(0xFFC6E8DD)
private val WarmDarkPositive = Color(0xFF4CC38A)
private val WarmDarkNegative = Color(0xFFE5484D)
private val WarmDarkErrorContainer = Color(0xFF381C1D)
private val WarmDarkOnErrorContainer = Color(0xFFF9C6C8)

// Deep Dark ramp (pure black AMOLED)
private val DeepDarkBackground = Color(0xFF000000)
private val DeepDarkCard = Color(0xFF0A0A0A)
private val DeepDarkRaised = Color(0xFF141414)

val LokaScanEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Immutable
data class LokaExtendedColors(
    val raised: Color,
    val muted: Color,
    val hairline: Color,
    val positive: Color,
)

private val LightLokaExtendedColors = LokaExtendedColors(
    raised = WarmLightRaised,
    muted = WarmLightMuted,
    hairline = WarmLightText.copy(alpha = 0.08f),
    positive = WarmLightPositive,
)

private val DarkLokaExtendedColors = LokaExtendedColors(
    raised = WarmDarkRaised,
    muted = WarmDarkMuted,
    hairline = WarmDarkText.copy(alpha = 0.08f),
    positive = WarmDarkPositive,
)

private val DeepDarkLokaExtendedColors = LokaExtendedColors(
    raised = DeepDarkRaised,
    muted = WarmDarkMuted,
    hairline = Color.White.copy(alpha = 0.10f),
    positive = WarmDarkPositive,
)

val LocalLokaColors = staticCompositionLocalOf { LightLokaExtendedColors }

private val LokaLightColorScheme = lightColorScheme(
    primary = WarmLightAccent,
    onPrimary = WarmLightOnAccent,
    primaryContainer = WarmLightAccentContainer,
    onPrimaryContainer = WarmLightOnAccentContainer,
    secondary = WarmLightSecondary,
    onSecondary = WarmLightCard,
    secondaryContainer = WarmLightRaised,
    onSecondaryContainer = WarmLightText,
    tertiary = WarmLightAccent,
    onTertiary = WarmLightOnAccent,
    background = WarmLightBackground,
    onBackground = WarmLightText,
    surface = WarmLightCard,
    onSurface = WarmLightText,
    surfaceVariant = WarmLightRaised,
    onSurfaceVariant = WarmLightSecondary,
    surfaceContainerLowest = WarmLightCard,
    surfaceContainerLow = WarmLightCard,
    surfaceContainer = WarmLightRaised,
    surfaceContainerHigh = WarmLightRaised,
    surfaceContainerHighest = WarmLightRaised,
    outline = WarmLightText.copy(alpha = 0.16f),
    outlineVariant = WarmLightText.copy(alpha = 0.08f),
    error = WarmLightNegative,
    onError = WarmLightOnAccent,
    errorContainer = WarmLightErrorContainer,
    onErrorContainer = WarmLightOnErrorContainer,
    inverseSurface = WarmDarkCard,
    inverseOnSurface = WarmDarkText,
    inversePrimary = WarmDarkAccent,
)

private val LokaDarkColorScheme = darkColorScheme(
    primary = WarmDarkAccent,
    onPrimary = WarmDarkOnAccent,
    primaryContainer = WarmDarkAccentContainer,
    onPrimaryContainer = WarmDarkOnAccentContainer,
    secondary = WarmDarkSecondary,
    onSecondary = WarmDarkBackground,
    secondaryContainer = WarmDarkRaised,
    onSecondaryContainer = WarmDarkText,
    tertiary = WarmDarkAccent,
    onTertiary = WarmDarkOnAccent,
    background = WarmDarkBackground,
    onBackground = WarmDarkText,
    surface = WarmDarkCard,
    onSurface = WarmDarkText,
    surfaceVariant = WarmDarkRaised,
    onSurfaceVariant = WarmDarkSecondary,
    surfaceContainerLowest = WarmDarkBackground,
    surfaceContainerLow = WarmDarkCard,
    surfaceContainer = WarmDarkCard,
    surfaceContainerHigh = WarmDarkRaised,
    surfaceContainerHighest = WarmDarkRaised,
    outline = WarmDarkText.copy(alpha = 0.16f),
    outlineVariant = WarmDarkText.copy(alpha = 0.08f),
    error = WarmDarkNegative,
    onError = WarmDarkOnAccent,
    errorContainer = WarmDarkErrorContainer,
    onErrorContainer = WarmDarkOnErrorContainer,
    inverseSurface = WarmLightCard,
    inverseOnSurface = WarmLightText,
    inversePrimary = WarmLightAccent,
)

private val LokaDeepDarkColorScheme = darkColorScheme(
    primary = WarmDarkAccent,
    onPrimary = WarmDarkOnAccent,
    primaryContainer = WarmDarkAccentContainer,
    onPrimaryContainer = WarmDarkOnAccentContainer,
    secondary = WarmDarkSecondary,
    onSecondary = DeepDarkBackground,
    secondaryContainer = DeepDarkRaised,
    onSecondaryContainer = WarmDarkText,
    tertiary = WarmDarkAccent,
    onTertiary = WarmDarkOnAccent,
    background = DeepDarkBackground,
    onBackground = WarmDarkText,
    surface = DeepDarkCard,
    onSurface = WarmDarkText,
    surfaceVariant = DeepDarkRaised,
    onSurfaceVariant = WarmDarkSecondary,
    surfaceContainerLowest = DeepDarkBackground,
    surfaceContainerLow = DeepDarkCard,
    surfaceContainer = DeepDarkCard,
    surfaceContainerHigh = DeepDarkRaised,
    surfaceContainerHighest = DeepDarkRaised,
    outline = Color.White.copy(alpha = 0.18f),
    outlineVariant = Color.White.copy(alpha = 0.10f),
    error = WarmDarkNegative,
    onError = WarmDarkOnAccent,
    errorContainer = WarmDarkErrorContainer,
    onErrorContainer = WarmDarkOnErrorContainer,
    inverseSurface = WarmLightCard,
    inverseOnSurface = WarmLightText,
    inversePrimary = WarmLightAccent,
)

val LokaTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
    ),
)

val LokaMonoTabularStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.sp,
    fontFeatureSettings = "tnum",
)

fun TextStyle.withTabularFigures(): TextStyle = copy(fontFeatureSettings = "tnum")

val LokaShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

object LokaTheme {
    val colors: LokaExtendedColors
        @Composable
        get() = LocalLokaColors.current
}

fun resolveIsDarkTheme(
    themeMode: AppThemeMode,
    isSystemDark: Boolean,
): Boolean = when (themeMode) {
    AppThemeMode.AUTO -> isSystemDark
    AppThemeMode.LIGHT -> false
    AppThemeMode.DARK,
    AppThemeMode.DEEP_DARK,
    -> true
}

@Composable
fun LokaScanTheme(
    themeMode: AppThemeMode = AppThemeMode.AUTO,
    content: @Composable () -> Unit,
) {
    val isDark = resolveIsDarkTheme(
        themeMode = themeMode,
        isSystemDark = isSystemInDarkTheme(),
    )
    val colorScheme = when {
        themeMode == AppThemeMode.DEEP_DARK -> LokaDeepDarkColorScheme
        isDark -> LokaDarkColorScheme
        else -> LokaLightColorScheme
    }
    val extendedColors = when {
        themeMode == AppThemeMode.DEEP_DARK -> DeepDarkLokaExtendedColors
        isDark -> DarkLokaExtendedColors
        else -> LightLokaExtendedColors
    }

    CompositionLocalProvider(LocalLokaColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LokaTypography,
            shapes = LokaShapes,
            content = content,
        )
    }
}
