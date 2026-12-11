package com.mini.pi.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class MiniPiColorTokens(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceMuted: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textDisabled: Color,
    val accent: Color,
    val accentInk: Color,
    val accentMuted: Color,
    val info: Color,
    val warning: Color,
    val error: Color,
    val onError: Color,
    val scrim: Color,
    val isDark: Boolean,
) {
    companion object {
        val Dark: MiniPiColorTokens = MiniPiColorTokens(
            background = Color(0xFF0F172A),
            surface = Color(0xFF131B2E),
            surfaceElevated = Color(0xFF1B2336),
            surfaceMuted = Color(0xFF272F42),
            border = Color(0xFF475569),
            borderStrong = Color(0xFF64748B),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFFA3B1C6),
            textDisabled = Color(0xFF64748B),
            accent = Color(0xFF22C55E),
            accentInk = Color(0xFF0F172A),
            accentMuted = Color(0xFF14532D),
            info = Color(0xFF60A5FA),
            warning = Color(0xFFF59E0B),
            error = Color(0xFFEF4444),
            onError = Color(0xFF0F172A),
            scrim = Color(0x99000000),
            isDark = true,
        )

        val Light: MiniPiColorTokens = MiniPiColorTokens(
            background = Color(0xFFF8FAFC),
            surface = Color(0xFFFFFFFF),
            surfaceElevated = Color(0xFFFFFFFF),
            surfaceMuted = Color(0xFFF1F5F9),
            border = Color(0xFFCBD5E1),
            borderStrong = Color(0xFF94A3B8),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            textDisabled = Color(0xFF94A3B8),
            accent = Color(0xFF15803D),
            accentInk = Color(0xFFFFFFFF),
            accentMuted = Color(0xFFDCFCE7),
            info = Color(0xFF2563EB),
            warning = Color(0xFFB45309),
            error = Color(0xFFDC2626),
            onError = Color(0xFFFFFFFF),
            scrim = Color(0x660F172A),
            isDark = false,
        )
    }
}

val LocalMiniPiColors: androidx.compose.runtime.ProvidableCompositionLocal<MiniPiColorTokens> =
    staticCompositionLocalOf { MiniPiColorTokens.Dark }
