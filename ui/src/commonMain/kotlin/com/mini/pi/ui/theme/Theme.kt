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

/**
 * M3 默认色板带紫色 tertiary/fixed 角色（issue #29 reviewer N2），这里把每个角色都映射到 design token，
 * 未定义语义的容器色用中性 surface，避免任何组件回落到 Material 默认紫。
 */
private fun MiniPiColorTokens.toColorScheme() = if (isDark) {
    darkColorScheme(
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
        primaryFixed = accentMuted,
        primaryFixedDim = accentMuted,
        onPrimaryFixed = textPrimary,
        onPrimaryFixedVariant = textSecondary,
        secondaryFixed = surfaceMuted,
        secondaryFixedDim = surfaceMuted,
        onSecondaryFixed = textPrimary,
        onSecondaryFixedVariant = textSecondary,
        tertiaryFixed = surfaceMuted,
        tertiaryFixedDim = surfaceMuted,
        onTertiaryFixed = textPrimary,
        onTertiaryFixedVariant = textSecondary,
    )
} else {
    lightColorScheme(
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
        primaryFixed = accentMuted,
        primaryFixedDim = accentMuted,
        onPrimaryFixed = accentInk,
        onPrimaryFixedVariant = accent,
        secondaryFixed = surfaceMuted,
        secondaryFixedDim = surfaceMuted,
        onSecondaryFixed = textPrimary,
        onSecondaryFixedVariant = textSecondary,
        tertiaryFixed = surfaceMuted,
        tertiaryFixedDim = surfaceMuted,
        onTertiaryFixed = textPrimary,
        onTertiaryFixedVariant = textSecondary,
    )
}
