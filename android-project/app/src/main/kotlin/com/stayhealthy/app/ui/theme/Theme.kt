package com.stayhealthy.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Stitch "SquadFit / stayHealthy" design tokens (Light Mode for Android Phone).
 * Uses Android system fonts (SansSerif + Monospace with tabular numerals).
 */
object StayHealthyColors {
    val Success = Color(0xFF15803D)
    val Warning = Color(0xFFB45309)
    val SurfaceContainerLowest = Color(0xFFFFFFFF)
    val SurfaceContainerLow = Color(0xFFF3F4F2)
    val SurfaceContainer = Color(0xFFEDEEEC)
    val SurfaceContainerHigh = Color(0xFFE7E8E6)
}

private val StayHealthyLightColors = lightColorScheme(
    primary = Color(0xFF2A4900),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF3F6212),
    onPrimaryContainer = Color(0xFFB2DD7F),
    secondary = Color(0xFF006398),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF5BB8FE),
    onSecondaryContainer = Color(0xFF00476E),
    tertiary = Color(0xFF6A265C),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF863E75),
    onTertiaryContainer = Color(0xFFFFBAE8),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    background = Color(0xFFF9FAF8),
    onBackground = Color(0xFF191C1B),
    surface = Color(0xFFF9FAF8),
    onSurface = Color(0xFF191C1B),
    surfaceVariant = Color(0xFFE0E5D2),
    onSurfaceVariant = Color(0xFF43493B),
    outline = Color(0xFF74796A),
    outlineVariant = Color(0xFFC4C9B7),
    surfaceContainerLowest = StayHealthyColors.SurfaceContainerLowest,
    surfaceContainerLow = StayHealthyColors.SurfaceContainerLow,
    surfaceContainer = StayHealthyColors.SurfaceContainer,
    surfaceContainerHigh = StayHealthyColors.SurfaceContainerHigh,
)

private val StayHealthyShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val StayHealthyTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.25).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.25).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
)

object MonoTypography {
    val large = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    )
    val medium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum",
    )
    val small = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    )
}

@Composable
fun StayHealthyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StayHealthyLightColors,
        shapes = StayHealthyShapes,
        typography = StayHealthyTypography,
        content = content,
    )
}
