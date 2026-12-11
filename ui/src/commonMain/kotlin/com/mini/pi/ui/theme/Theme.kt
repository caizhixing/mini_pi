package com.mini.pi.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.mini.pi.shared.domain.ThemeMode

@Composable
fun MiniPiTheme(themeMode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val colors = if (isDark(themeMode)) MiniPiColorTokens.Dark else MiniPiColorTokens.Light
    CompositionLocalProvider(LocalMiniPiColors provides colors) {
        MaterialTheme(
            colorScheme = colors.toColorScheme(),
            typography = MiniPiTypography.typography(),
            shapes = MiniPiShapes.material,
            content = content,
        )
    }
}

@Composable
private fun isDark(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> systemPrefersDark() ?: MiniPiColorTokens.Dark.isDark
}

private fun MiniPiColorTokens.toColorScheme() = if (isDark) {
    darkColorScheme(
        primary = accent,
        onPrimary = accentInk,
        primaryContainer = accentMuted,
        onPrimaryContainer = textPrimary,
        secondary = info,
        onSecondary = onError,
        background = background,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceMuted,
        onSurfaceVariant = textSecondary,
        surfaceContainer = surfaceElevated,
        outline = border,
        outlineVariant = borderStrong,
        error = error,
        onError = onError,
        scrim = scrim,
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = accentInk,
        primaryContainer = accentMuted,
        onPrimaryContainer = textPrimary,
        secondary = info,
        onSecondary = onError,
        background = background,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceMuted,
        onSurfaceVariant = textSecondary,
        surfaceContainer = surfaceElevated,
        outline = border,
        outlineVariant = borderStrong,
        error = error,
        onError = onError,
        scrim = scrim,
    )
}
