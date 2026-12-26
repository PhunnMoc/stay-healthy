package com.stayhealthy.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val StayHealthyLightColors = lightColorScheme(
    primary = Color(0xFF0D7A5F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC5F2E2),
    onPrimaryContainer = Color(0xFF002117),
    secondary = Color(0xFFD97706),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFEF3C7),
    onSecondaryContainer = Color(0xFF451A03),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color.White,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF475569),
)

@Composable
fun StayHealthyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StayHealthyLightColors,
        content = content,
    )
}
