package com.dozealarm.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.dozealarm.domain.AppThemeMode

private val NightColorScheme = darkColorScheme(
    // Indigo runs the app; amber (tertiary) is kept for wake-up moments only.
    primary = Color(0xFF818CF8),
    onPrimary = Color(0xFF0E1338),
    primaryContainer = Color(0xFF1E2246),
    onPrimaryContainer = Color(0xFFC7D2FE),
    secondary = Color(0xFFA5B4FC),
    onSecondary = Color(0xFF0E1338),
    secondaryContainer = Color(0xFF1E2246),
    onSecondaryContainer = Color(0xFFC7D2FE),
    tertiary = Color(0xFFF59E0B),
    onTertiary = Color(0xFF1A1200),
    tertiaryContainer = Color(0xFF332308),
    onTertiaryContainer = Color(0xFFFDE68A),
    background = Color(0xFF0B0F17),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF131926),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1C2436),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF28334A),
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0A0A)
)

private val DaylightColorScheme = lightColorScheme(
    // Indigo runs the app; amber (tertiary) is kept for wake-up moments only.
    primary = Color(0xFF4F46E5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0E7FF),
    onPrimaryContainer = Color(0xFF312E81),
    secondary = Color(0xFF6366F1),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF312E81),
    tertiary = Color(0xFFD97706),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFECEFF6),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFD5DCE8),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF)
)

@Composable
fun DozeAlarmTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM, AppThemeMode.DYNAMIC -> isSystemInDarkTheme()
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }
    val context = LocalContext.current
    val colorScheme = when {
        themeMode == AppThemeMode.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        isDark -> NightColorScheme
        else -> DaylightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            // Bars are transparent (edge-to-edge); only the icon contrast depends on our theme.
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
