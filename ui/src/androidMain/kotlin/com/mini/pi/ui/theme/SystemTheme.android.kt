package com.mini.pi.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable

@Composable
internal actual fun systemPrefersDark(): Boolean? = isSystemInDarkTheme()
