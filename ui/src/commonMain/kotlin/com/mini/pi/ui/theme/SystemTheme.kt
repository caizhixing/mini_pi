package com.mini.pi.ui.theme

import androidx.compose.runtime.Composable

/**
 * 返回系统深色偏好；null 表示当前平台没有可靠的系统主题 API（桌面 SYSTEM 主题兜底 DARK）。
 */
@Composable
internal expect fun systemPrefersDark(): Boolean?
