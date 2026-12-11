package com.mini.pi.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.mini.pi.shared.domain.ChatEngineFactory
import com.mini.pi.shared.domain.EnginePaths
import com.mini.pi.shared.domain.PreferencesSettingsStore
import com.mini.pi.ui.MiniPiApp
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.io.File
import javax.swing.Timer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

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
                // close() 内的 Shell.killAll 会同步 taskkill 子进程（最坏约 2s/进程），
                // 空闲关窗实测约 0.3s；运行中任务的异步化/超时留待后续迭代。
                engine.close()
                engineScope.cancel()
                exitApplication()
            },
            title = "MiniPi",
            state = windowState,
        ) {
            // Windows 上 JFrame.minimumSize 写入原生 min-track 时不换算 DPI（按物理像素），
            // 150% 下 Dimension(960,600) 实际只允许 640×400dp；因此改在 Java 侧按 AWT
            // 用户单位（1 单位 = 1dp）钳制，150% 下回弹到 1440×900 物理像素。
            // 真实拖拽时 setSize 会被后续尺寸消息覆盖，故在最后一次 resize 事件后延迟校正。
            DisposableEffect(window) {
                val clampTimer = Timer(RESIZE_CLAMP_DELAY_MS) { clampWindowToMinimumSize(window) }.apply {
                    isRepeats = false
                }
                val clampOnResize = object : ComponentAdapter() {
                    override fun componentResized(event: ComponentEvent) {
                        clampWindowToMinimumSize(window)
                        clampTimer.restart()
                    }
                }
                window.addComponentListener(clampOnResize)
                onDispose {
                    window.removeComponentListener(clampOnResize)
                    clampTimer.stop()
                }
            }
            MiniPiApp(engine)
        }
    }
}

private const val MIN_WINDOW_WIDTH_DP = 960
private const val MIN_WINDOW_HEIGHT_DP = 600
private const val RESIZE_CLAMP_DELAY_MS = 120

private fun clampWindowToMinimumSize(window: Window) {
    if (window.width < MIN_WINDOW_WIDTH_DP || window.height < MIN_WINDOW_HEIGHT_DP) {
        window.setSize(
            maxOf(window.width, MIN_WINDOW_WIDTH_DP),
            maxOf(window.height, MIN_WINDOW_HEIGHT_DP),
        )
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
