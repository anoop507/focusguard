package com.example.appblocker.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class AppThemeStyle {
    MONOCHROME,
    EMERALD
}

private val DarkMonoColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    secondary = DarkSurfaceElevated,
    onSecondary = DarkTextPrimary,
    tertiary = DarkTextSecondary,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = DarkTextMuted,
    error = BlockedRose,
    onError = DarkTextPrimary
)

private val LightMonoColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    secondary = LightSurfaceElevated,
    onSecondary = LightTextPrimary,
    tertiary = LightTextSecondary,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightTextMuted,
    error = BlockedRose,
    onError = LightOnPrimary
)

private val DarkEmeraldColorScheme = DarkMonoColorScheme.copy(
    primary = EmeraldDarkPrimary,
    onPrimary = EmeraldDarkOnPrimary
)

private val LightEmeraldColorScheme = LightMonoColorScheme.copy(
    primary = EmeraldLightPrimary,
    onPrimary = EmeraldLightOnPrimary
)

@Composable
fun AppBlockerTheme(
    themeStyle: AppThemeStyle = AppThemeStyle.MONOCHROME,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeStyle) {
        AppThemeStyle.MONOCHROME -> if (darkTheme) DarkMonoColorScheme else LightMonoColorScheme
        AppThemeStyle.EMERALD -> if (darkTheme) DarkEmeraldColorScheme else LightEmeraldColorScheme
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = colorScheme.background.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = colorScheme.background.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
