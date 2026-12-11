package com.mini.pi.shared.domain

import java.io.File

data class EnginePaths(
    val dataDir: File,
    val workspaceDir: File,
    val sessionsDir: File,
    val osName: String,
)
