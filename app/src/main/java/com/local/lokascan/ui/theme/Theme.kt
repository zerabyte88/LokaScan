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

// Cobalt Light ramp (archival paper and cobalt ink)
private val CobaltLightBackground = Color(0xFFF4F6F9)
private val CobaltLightCard = Color(0xFFFFFFFF)
private val CobaltLightRaised = Color(0xFFE8EDF4)
private val CobaltLightText = Color(0xFF111827)
private val CobaltLightSecondary = Color(0xFF475569)
private val CobaltLightMuted = Color(0xFF5D6B80)
private val CobaltLightAccent = Color(0xFF1D5FD6)
private val CobaltLightOnAccent = Color(0xFFFFFFFF)
private val CobaltLightAccentContainer = Color(0xFFE3EDFD)
private val CobaltLightOnAccentContainer = Color(0xFF123C8A)
private val CobaltLightPositive = Color(0xFF15803D)
private val CobaltLightNegative = Color(0xFFDC2626)
private val CobaltLightErrorContainer = Color(0xFFFEECEC)
private val CobaltLightOnErrorContainer = Color(0xFF991B1B)

// Cobalt Dark ramp (midnight slate and sky cobalt)
private val CobaltDarkBackground = Color(0xFF0E1218)
private val CobaltDarkCard = Color(0xFF151B24)
private val CobaltDarkRaised = Color(0xFF1F2734)
private val CobaltDarkText = Color(0xFFF1F5F9)
private val CobaltDarkSecondary = Color(0xFF9AA8BD)
private val CobaltDarkMuted = Color(0xFF7B8BA3)
private val CobaltDarkAccent = Color(0xFF60A5FA)
private val CobaltDarkOnAccent = Color(0xFF0B1524)
private val CobaltDarkAccentContainer = Color(0xFF182942)
private val CobaltDarkOnAccentContainer = Color(0xFFCFE3FF)
private val CobaltDarkPositive = Color(0xFF4ADE80)
private val CobaltDarkNegative = Color(0xFFF87171)
private val CobaltDarkErrorContainer = Color(0xFF361A1E)
private val CobaltDarkOnErrorContainer = Color(0xFFFECACA)

// Deep Dark ramp (pure black AMOLED with crisp slate steps)
private val DeepDarkBackground = Color(0xFF000000)
private val DeepDarkCard = Color(0xFF101318)
private val DeepDarkRaised = Color(0xFF1A2029)
private val DeepDarkText = Color(0xFFF3F6FA)
private val DeepDarkOnAccent = Color(0xFF091220)
private val DeepDarkAccentContainer = Color(0xFF142338)
private val DeepDarkErrorContainer = Color(0xFF30161A)

val LokaScanEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Immutable
data class LokaExtendedColors(
    val raised: Color,
    val muted: Color,
    val hairline: Color,
    val positive: Color,
)

private val LightLokaExtendedColors = LokaExtendedColors(
    raised = CobaltLightRaised,
    muted = CobaltLightMuted,
    hairline = CobaltLightText.copy(alpha = 0.08f),
    positive = CobaltLightPositive,
)

private val DarkLokaExtendedColors = LokaExtendedColors(
    raised = CobaltDarkRaised,
    muted = CobaltDarkMuted,
    hairline = CobaltDarkText.copy(alpha = 0.09f),
    positive = CobaltDarkPositive,
)

private val DeepDarkLokaExtendedColors = LokaExtendedColors(
    raised = DeepDarkRaised,
    muted = CobaltDarkMuted,
    hairline = Color.White.copy(alpha = 0.10f),
    positive = CobaltDarkPositive,
)

val LocalLokaColors = staticCompositionLocalOf { LightLokaExtendedColors }

private val LokaLightColorScheme = lightColorScheme(
    primary = CobaltLightAccent,
    onPrimary = CobaltLightOnAccent,
    primaryContainer = CobaltLightAccentContainer,
    onPrimaryContainer = CobaltLightOnAccentContainer,
    secondary = CobaltLightSecondary,
    onSecondary = CobaltLightCard,
    secondaryContainer = CobaltLightRaised,
    onSecondaryContainer = CobaltLightText,
    tertiary = CobaltLightAccent,
    onTertiary = CobaltLightOnAccent,
    background = CobaltLightBackground,
    onBackground = CobaltLightText,
    surface = CobaltLightCard,
    onSurface = CobaltLightText,
    surfaceVariant = CobaltLightRaised,
    onSurfaceVariant = CobaltLightSecondary,
    surfaceContainerLowest = CobaltLightCard,
    surfaceContainerLow = CobaltLightCard,
    surfaceContainer = CobaltLightRaised,
    surfaceContainerHigh = CobaltLightRaised,
    surfaceContainerHighest = CobaltLightRaised,
    outline = CobaltLightText.copy(alpha = 0.15f),
    outlineVariant = CobaltLightText.copy(alpha = 0.08f),
    error = CobaltLightNegative,
    onError = CobaltLightOnAccent,
    errorContainer = CobaltLightErrorContainer,
    onErrorContainer = CobaltLightOnErrorContainer,
    inverseSurface = CobaltDarkCard,
    inverseOnSurface = CobaltDarkText,
    inversePrimary = CobaltDarkAccent,
)

private val LokaDarkColorScheme = darkColorScheme(
    primary = CobaltDarkAccent,
    onPrimary = CobaltDarkOnAccent,
    primaryContainer = CobaltDarkAccentContainer,
    onPrimaryContainer = CobaltDarkOnAccentContainer,
    secondary = CobaltDarkSecondary,
    onSecondary = CobaltDarkBackground,
    secondaryContainer = CobaltDarkRaised,
    onSecondaryContainer = CobaltDarkText,
    tertiary = CobaltDarkAccent,
    onTertiary = CobaltDarkOnAccent,
    background = CobaltDarkBackground,
    onBackground = CobaltDarkText,
    surface = CobaltDarkCard,
    onSurface = CobaltDarkText,
    surfaceVariant = CobaltDarkRaised,
    onSurfaceVariant = CobaltDarkSecondary,
    surfaceContainerLowest = CobaltDarkBackground,
    surfaceContainerLow = CobaltDarkCard,
    surfaceContainer = CobaltDarkCard,
    surfaceContainerHigh = CobaltDarkRaised,
    surfaceContainerHighest = CobaltDarkRaised,
    outline = CobaltDarkText.copy(alpha = 0.16f),
    outlineVariant = CobaltDarkText.copy(alpha = 0.09f),
    error = CobaltDarkNegative,
    onError = CobaltDarkOnAccent,
    errorContainer = CobaltDarkErrorContainer,
    onErrorContainer = CobaltDarkOnErrorContainer,
    inverseSurface = CobaltLightCard,
    inverseOnSurface = CobaltLightText,
    inversePrimary = CobaltLightAccent,
)

private val LokaDeepDarkColorScheme = darkColorScheme(
    primary = CobaltDarkAccent,
    onPrimary = DeepDarkOnAccent,
    primaryContainer = DeepDarkAccentContainer,
    onPrimaryContainer = CobaltDarkOnAccentContainer,
    secondary = CobaltDarkSecondary,
    onSecondary = DeepDarkBackground,
    secondaryContainer = DeepDarkRaised,
    onSecondaryContainer = DeepDarkText,
    tertiary = CobaltDarkAccent,
    onTertiary = DeepDarkOnAccent,
    background = DeepDarkBackground,
    onBackground = DeepDarkText,
    surface = DeepDarkCard,
    onSurface = DeepDarkText,
    surfaceVariant = DeepDarkRaised,
    onSurfaceVariant = CobaltDarkSecondary,
    surfaceContainerLowest = DeepDarkBackground,
    surfaceContainerLow = DeepDarkCard,
    surfaceContainer = DeepDarkCard,
    surfaceContainerHigh = DeepDarkRaised,
    surfaceContainerHighest = DeepDarkRaised,
    outline = Color.White.copy(alpha = 0.18f),
    outlineVariant = Color.White.copy(alpha = 0.10f),
    error = CobaltDarkNegative,
    onError = DeepDarkOnAccent,
    errorContainer = DeepDarkErrorContainer,
    onErrorContainer = CobaltDarkOnErrorContainer,
    inverseSurface = CobaltLightCard,
    inverseOnSurface = CobaltLightText,
    inversePrimary = CobaltLightAccent,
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
