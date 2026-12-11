package com.mini.pi.shared.domain

import com.mini.pi.core.EnvironmentInfo
import com.mini.pi.core.PromptBuilder
import com.mini.pi.core.Shell
import com.mini.pi.core.SystemClock
import com.mini.pi.core.Workspace
import com.mini.pi.core.compact.PicoCompactor
import com.mini.pi.core.platform.JvmShell
import com.mini.pi.core.platform.JvmWorkspace
import com.mini.pi.core.prompt.PicoPromptBuilder
import com.mini.pi.core.provider.OpenAiProvider
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.domain.impl.ChatEngineImpl
import kotlinx.coroutines.CoroutineScope

object ChatEngineFactory {
    /**
     * 新增参数全部有默认值：不传时与 v2 完全一致（JvmWorkspace/JvmShell/PicoPromptBuilder/默认工具集），
     * 桌面 coding 宿主因此不用改调用点；Android 端由 V3-03/V3-04 注入设备实现，V3-10 只做端到端接线（D40）。
     */
    fun create(
        paths: EnginePaths,
        settingsStore: SettingsStore,
        parentScope: CoroutineScope,
        workspace: Workspace? = null,
        shell: Shell? = null,
        toolFactory: ((ToolGateProvider) -> List<AgentTool>)? = null,
        promptBuilderFactory: ((EnvironmentInfo) -> PromptBuilder)? = null,
    ): ChatEngine {
        paths.dataDir.mkdirs()
        paths.workspaceDir.mkdirs()
        paths.sessionsDir.mkdirs()
        val activeWorkspace = workspace ?: JvmWorkspace(paths.workspaceDir)
        return ChatEngineImpl(
            settingsStore = settingsStore,
            workspace = activeWorkspace,
            shell = shell ?: JvmShell(paths.workspaceDir.path),
            providerFactory = { settings -> OpenAiProvider(settings.baseUrl, settings.apiKey, settings.model) },
            compactorFactory = { provider, settings -> PicoCompactor(provider, settings.model) },
            promptBuilderFactory = promptBuilderFactory
                ?: { environment -> PicoPromptBuilder(activeWorkspace, environment) },
            sessionsDir = paths.sessionsDir,
            clock = SystemClock,
            parentScope = parentScope,
            osName = paths.osName,
            toolFactory = toolFactory,
        )
    }
}
