package com.mini.pi.ui.common

import androidx.compose.ui.graphics.Color

internal fun colorWithAlpha(color: Color, alpha: Float): Color = color.copy(alpha = alpha)
