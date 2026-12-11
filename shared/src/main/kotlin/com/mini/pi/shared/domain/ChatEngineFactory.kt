package com.mini.pi.shared.domain

import com.mini.pi.core.SystemClock
import com.mini.pi.core.compact.PicoCompactor
import com.mini.pi.core.platform.JvmShell
import com.mini.pi.core.platform.JvmWorkspace
import com.mini.pi.core.prompt.PicoPromptBuilder
import com.mini.pi.core.provider.OpenAiProvider
import com.mini.pi.shared.domain.impl.ChatEngineImpl
import kotlinx.coroutines.CoroutineScope

object ChatEngineFactory {
    fun create(paths: EnginePaths, settingsStore: SettingsStore, parentScope: CoroutineScope): ChatEngine {
        paths.dataDir.mkdirs()
        paths.workspaceDir.mkdirs()
        paths.sessionsDir.mkdirs()
        val workspace = JvmWorkspace(paths.workspaceDir)
        return ChatEngineImpl(
            settingsStore = settingsStore,
            workspace = workspace,
            shell = JvmShell(paths.workspaceDir.path),
            providerFactory = { settings -> OpenAiProvider(settings.baseUrl, settings.apiKey, settings.model) },
            compactorFactory = { provider, settings -> PicoCompactor(provider, settings.model) },
            promptBuilderFactory = { environment -> PicoPromptBuilder(workspace, environment) },
            sessionsDir = paths.sessionsDir,
            clock = SystemClock,
            parentScope = parentScope,
            osName = paths.osName,
        )
    }
}
