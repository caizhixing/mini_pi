package com.mini.pi

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.mini.pi.core.SystemClock
import com.mini.pi.core.compact.PicoCompactor
import com.mini.pi.core.platform.JvmShell
import com.mini.pi.core.platform.JvmWorkspace
import com.mini.pi.core.prompt.PicoPromptBuilder
import com.mini.pi.core.provider.OpenAiProvider
import com.mini.pi.domain.ChatEngine
import com.mini.pi.domain.SettingsStore
import com.mini.pi.domain.impl.ChatEngineImpl
import com.mini.pi.domain.impl.DataStoreSettingsStore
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
    private val workspace = JvmWorkspace(File(filesDir, WORKSPACE_DIR).apply { mkdirs() })
    private val sessionsDir = File(filesDir, SESSIONS_DIR).apply { mkdirs() }
    private val settingsStore: SettingsStore = DataStoreSettingsStore(context.applicationContext.settingsDataStore)

    val engine: ChatEngine = ChatEngineImpl(
        settingsStore = settingsStore,
        workspace = workspace,
        shell = JvmShell(workspace.rootPath),
        providerFactory = { settings -> OpenAiProvider(settings.baseUrl, settings.apiKey, settings.model) },
        compactorFactory = { provider, settings -> PicoCompactor(provider, settings.model) },
        promptBuilderFactory = { environment -> PicoPromptBuilder(workspace, environment) },
        sessionsDir = sessionsDir,
        clock = SystemClock,
        parentScope = scope,
    )

    private companion object {
        const val WORKSPACE_DIR = "workspace"
        const val SESSIONS_DIR = "sessions"
    }
}

private val Context.settingsDataStore by preferencesDataStore(name = "settings")
