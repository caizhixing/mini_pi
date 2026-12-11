package com.mini.pi

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.mini.pi.data.DataStoreSettingsStore
import com.mini.pi.device.DataStoreDeviceSettingsStore
import com.mini.pi.device.DeviceSettingsStore
import com.mini.pi.shared.domain.ChatEngine
import com.mini.pi.shared.domain.ChatEngineFactory
import com.mini.pi.shared.domain.EnginePaths
import com.mini.pi.shared.domain.SettingsStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 手工装配入口：Activity 层只依赖 [engine]。
 * JvmShell 与 JsonlSessionStore 共用 filesDir 下的 workspace 作为 cwd，保证会话记录里的路径可定位。
 */
class AppContainer(context: Context) {
    private val filesDir: File = context.applicationContext.filesDir
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settingsStore: SettingsStore = DataStoreSettingsStore(context.applicationContext.settingsDataStore)
    private val paths = EnginePaths(
        dataDir = filesDir,
        workspaceDir = File(filesDir, WORKSPACE_DIR).apply { mkdirs() },
        sessionsDir = File(filesDir, SESSIONS_DIR).apply { mkdirs() },
        osName = System.getProperty("os.name") ?: "Android",
    )

    val engine: ChatEngine = ChatEngineFactory.create(paths, settingsStore, scope)
    val deviceSettingsStore: DeviceSettingsStore =
        DataStoreDeviceSettingsStore(context.applicationContext.deviceSettingsDataStore)

    private companion object {
        const val WORKSPACE_DIR = "workspace"
        const val SESSIONS_DIR = "sessions"
    }
}

private val Context.settingsDataStore by preferencesDataStore(name = "settings")
private val Context.deviceSettingsDataStore by preferencesDataStore(name = "device_settings")
