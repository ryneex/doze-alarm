package com.dozealarm.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NightColorScheme = darkColorScheme(
    primary = Color(0xFFF59E0B),
    onPrimary = Color(0xFF1A1200),
    primaryContainer = Color(0xFF3A2806),
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = Color(0xFF818CF8),
    onSecondary = Color(0xFF0E1338),
    secondaryContainer = Color(0xFF1E2246),
    onSecondaryContainer = Color(0xFFC7D2FE),
    background = Color(0xFF0D1117),
    onBackground = Color(0xFFF0F4F8),
    surface = Color(0xFF151B23),
    onSurface = Color(0xFFF0F4F8),
    surfaceVariant = Color(0xFF1E2633),
    onSurfaceVariant = Color(0xFF9BA8B8),
    outline = Color(0xFF2D3748),
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0A0A)
)

@Composable
fun DozeAlarmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NightColorScheme,
        content = content
    )
}
