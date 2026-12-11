package com.mini.pi.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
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

private fun MiniPiColorTokens.toColorScheme(): ColorScheme = if (isDark) darkScheme() else lightScheme()

private fun MiniPiColorTokens.darkScheme(): ColorScheme {
    val base = darkColorScheme(
        primary = accent,
        onPrimary = accentInk,
        primaryContainer = accentMuted,
        onPrimaryContainer = textPrimary,
        inversePrimary = accentMuted,
        secondary = info,
        onSecondary = onError,
        secondaryContainer = surfaceMuted,
        onSecondaryContainer = textPrimary,
        tertiary = borderStrong,
        onTertiary = surface,
        tertiaryContainer = surfaceMuted,
        onTertiaryContainer = textPrimary,
        background = background,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceMuted,
        onSurfaceVariant = textSecondary,
        surfaceTint = accent,
        inverseSurface = textPrimary,
        inverseOnSurface = background,
        error = error,
        onError = onError,
        errorContainer = surfaceMuted,
        onErrorContainer = error,
        outline = border,
        outlineVariant = borderStrong,
        scrim = scrim,
        surfaceBright = surfaceElevated,
        surfaceDim = background,
        surfaceContainer = surfaceElevated,
        surfaceContainerHigh = surfaceElevated,
        surfaceContainerHighest = surfaceMuted,
        surfaceContainerLow = surface,
        surfaceContainerLowest = background,
    )
    return withFixedRoles(base = base, onPrimaryFixed = textPrimary, onPrimaryFixedVariant = textSecondary)
}

private fun MiniPiColorTokens.lightScheme(): ColorScheme {
    val base = lightColorScheme(
        primary = accent,
        onPrimary = accentInk,
        primaryContainer = accentMuted,
        onPrimaryContainer = textPrimary,
        inversePrimary = accentMuted,
        secondary = info,
        onSecondary = onError,
        secondaryContainer = surfaceMuted,
        onSecondaryContainer = textPrimary,
        tertiary = borderStrong,
        onTertiary = surface,
        tertiaryContainer = surfaceMuted,
        onTertiaryContainer = textPrimary,
        background = background,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceMuted,
        onSurfaceVariant = textSecondary,
        surfaceTint = accent,
        inverseSurface = textPrimary,
        inverseOnSurface = background,
        error = error,
        onError = onError,
        errorContainer = surfaceMuted,
        onErrorContainer = error,
        outline = border,
        outlineVariant = borderStrong,
        scrim = scrim,
        surfaceBright = surface,
        surfaceDim = surfaceMuted,
        surfaceContainer = surfaceElevated,
        surfaceContainerHigh = surface,
        surfaceContainerHighest = surfaceMuted,
        surfaceContainerLow = surface,
        surfaceContainerLowest = background,
    )
    return withFixedRoles(base = base, onPrimaryFixed = accentInk, onPrimaryFixedVariant = accent)
}

private fun MiniPiColorTokens.withFixedRoles(
    base: ColorScheme,
    onPrimaryFixed: Color,
    onPrimaryFixedVariant: Color,
): ColorScheme = base.copy(
    primaryFixed = accentMuted,
    primaryFixedDim = accentMuted,
    onPrimaryFixed = onPrimaryFixed,
    onPrimaryFixedVariant = onPrimaryFixedVariant,
    secondaryFixed = surfaceMuted,
    secondaryFixedDim = surfaceMuted,
    onSecondaryFixed = textPrimary,
    onSecondaryFixedVariant = textSecondary,
    tertiaryFixed = surfaceMuted,
    tertiaryFixedDim = surfaceMuted,
    onTertiaryFixed = textPrimary,
    onTertiaryFixedVariant = textSecondary,
)
