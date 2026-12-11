package com.mini.pi

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.mini.pi.core.platform.JvmWorkspace
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.data.DataStoreSettingsStore
import com.mini.pi.device.AccessibilityCapabilityProbe
import com.mini.pi.device.AndroidCapabilitySources
import com.mini.pi.device.CapabilityCenterViewModel
import com.mini.pi.device.CapabilityRegistry
import com.mini.pi.device.CapabilityRegistryView
import com.mini.pi.device.DataStoreDeviceSettingsStore
import com.mini.pi.device.DevicePromptBuilder
import com.mini.pi.device.DeviceSettingsStore
import com.mini.pi.device.DeviceToolSet
import com.mini.pi.device.DeviceToolSetFactory
import com.mini.pi.device.PicoAccessibilityService
import com.mini.pi.device.PlatformCapabilityProbe
import com.mini.pi.device.SettingsAccessibilityEnabledSource
import com.mini.pi.shared.domain.ChatEngine
import com.mini.pi.shared.domain.ChatEngineFactory
import com.mini.pi.shared.domain.EnginePaths
import com.mini.pi.shared.domain.SettingsStore
import com.mini.pi.shared.domain.ToolGateProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 手工装配入口：Activity 层只依赖 [engine]。
 * Android 是设备 Agent（D40）：工具集与 prompt 都走设备实现，不构造 JvmShell；
 * workspace 仍是 filesDir 下的私有目录（D41），会话记录与会话文件同根，保证路径可定位。
 */
class AppContainer(context: Context) {
    private val filesDir: File = context.applicationContext.filesDir
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settingsStore: SettingsStore = DataStoreSettingsStore(context.applicationContext.settingsDataStore)
    private val paths = EnginePaths(
        dataDir = filesDir,
        workspaceDir = File(filesDir, WORKSPACE_DIR).apply { mkdirs() },
        sessionsDir = File(filesDir, SESSIONS_DIR).apply { mkdirs() },
        osName = SYSTEM_OS,
    )
    private val workspace = JvmWorkspace(paths.workspaceDir)

    val deviceSettingsStore: DeviceSettingsStore =
        DataStoreDeviceSettingsStore(context.applicationContext.deviceSettingsDataStore)

    private val capabilityRegistry = CapabilityRegistry(
        probes = listOf(
            AccessibilityCapabilityProbe(
                enabledSource = SettingsAccessibilityEnabledSource(context.applicationContext),
                connectionState = PicoAccessibilityService.connectionState,
            ),
            PlatformCapabilityProbe(AndroidCapabilitySources(context.applicationContext)),
        ),
    )
    private val capabilityView = CapabilityRegistryView(capabilityRegistry)
    val capabilityCenterViewModel = CapabilityCenterViewModel(
        registry = capabilityRegistry,
        scope = scope,
    )

    val engine: ChatEngine = ChatEngineFactory.create(
        paths = paths,
        settingsStore = settingsStore,
        parentScope = scope,
        workspace = workspace,
        shell = DeviceToolSet.DeviceShell,
        toolFactory = { gate -> deviceTools(gate) },
        promptBuilderFactory = { _ -> DevicePromptBuilder() },
    )

    private fun deviceTools(gate: ToolGateProvider): List<AgentTool> =
        DeviceToolSetFactory.create(workspace, capabilities = capabilityView, gateProvider = gate)

    init {
        scope.launch(Dispatchers.Default) { capabilityRegistry.refresh() }
    }

    private companion object {
        const val WORKSPACE_DIR = "workspace"
        const val SESSIONS_DIR = "sessions"
        const val SYSTEM_OS = "Android"
    }
}

private val Context.settingsDataStore by preferencesDataStore(name = "settings")
private val Context.deviceSettingsDataStore by preferencesDataStore(name = "device_settings")
