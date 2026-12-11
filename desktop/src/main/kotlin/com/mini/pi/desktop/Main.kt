package com.mini.pi.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.mini.pi.shared.domain.ChatEngineFactory
import com.mini.pi.shared.domain.EnginePaths
import com.mini.pi.shared.domain.PreferencesSettingsStore
import com.mini.pi.ui.MiniPiApp
import java.awt.Dimension
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking

fun main() {
    val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val engine = ChatEngineFactory.create(
        paths = resolveEnginePaths(),
        settingsStore = PreferencesSettingsStore(),
        parentScope = engineScope,
    )
    application {
        val windowState = rememberWindowState(width = 1280.dp, height = 820.dp)
        Window(
            onCloseRequest = {
                runBlocking { engine.close() }
                engineScope.cancel()
                exitApplication()
            },
            title = "MiniPi",
            state = windowState,
        ) {
            // Compose Desktop 的 WindowState / minimumSize 都落到 AWT 用户坐标，而 Windows 上
            // AWT 用户坐标 1 单位即 1 dp；这里若再乘 LocalDensity.density，150% 缩放下最小窗口会翻倍。
            LaunchedEffect(window) {
                window.minimumSize = Dimension(960, 600)
            }
            MiniPiApp(engine)
        }
    }
}

private fun resolveEnginePaths(): EnginePaths {
    val dataDir = appDataDir()
    return EnginePaths(
        dataDir = dataDir,
        workspaceDir = File(dataDir, "workspace"),
        sessionsDir = File(dataDir, "sessions"),
        osName = System.getProperty("os.name") ?: "Windows",
    )
}

private fun appDataDir(): File {
    val roamingAppData = System.getenv("APPDATA")
    return if (roamingAppData.isNullOrBlank()) {
        File(System.getProperty("user.home"), ".mini-pi")
    } else {
        File(roamingAppData, "MiniPi")
    }
}
