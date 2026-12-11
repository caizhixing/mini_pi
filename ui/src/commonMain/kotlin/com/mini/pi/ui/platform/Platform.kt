package com.mini.pi.ui.platform

internal enum class PiPlatform { ANDROID, DESKTOP }

internal expect val piPlatform: PiPlatform
