package com.mini.pi.device

import com.mini.pi.core.Shell
import com.mini.pi.core.ShellResult
import com.mini.pi.core.Workspace
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import com.mini.pi.shared.device.CapabilityView
import com.mini.pi.shared.device.DeviceToolName
import com.mini.pi.shared.device.DeviceToolSetCore
import com.mini.pi.shared.device.UiRefRegistry
import com.mini.pi.shared.device.UiTreeSerializer
import com.mini.pi.shared.domain.ToolGateProvider

/**
 * Android 侧设备 Agent 的工具集（contract §4 V3-10 / D40 + V3-07）。
 * 工具内容来自 :shared 的 [DeviceToolSetCore]；这里只装配 Android 侧依赖，
 * 默认含 `read`/`write`/`ls`/`device_capabilities`/`ui_observe`/`ui_wait`，不含 `bash`/`edit`。
 *
 * ui 工具挂在能力来源上而不是「注册时判断一次」：无障碍授权与 Service 连接都能在运行中变化，
 * 执行时的 `CapabilityNeed` 才是事实；缺能力时工具仍在名单里，但返回 `NEEDS_PERMISSION`（FR-G G2）。
 * 两个工具共享同一份 serializer/ref 注册表，读树与序列化在工具内切到后台 dispatcher（NFR-2）。
 */
object DeviceToolSet {
    fun create(
        workspace: Workspace,
        capabilitySource: CapabilityView,
        gateProvider: ToolGateProvider,
    ): List<AgentTool> {
        val refs = UiRefRegistry()
        val serializer = UiTreeSerializer(refs)
        // 延迟到真正读树时才解析 Service：缺能力路径不触碰 Android 无障碍类，JVM 单测也能安全装配。
        val reader = UiTreeReader { AccessibilityTreeReader(PicoAccessibilityService.connectionState).readTree() }
        val uiTools = listOf(
            UiObserveTool(reader, capabilitySource, serializer),
            UiWaitTool(reader, capabilitySource, serializer),
        )
        return DeviceToolSetCore.assemble(workspace, DeviceShell, gateProvider, capabilitySource) + uiTools
    }

    fun names(): List<String> =
        DeviceToolSetCore.names() + listOf(DeviceToolName.UI_OBSERVE.toolName, DeviceToolName.UI_WAIT.toolName)

    /**
     * 设备 Agent 没有 shell：v3 只走设备工具（D36/D40）。保留这个 Shell 只为满足 core 的
     * `DefaultTools.create(workspace, shell, confirmation)` 签名；任何调用都必须失败，
     * 不能静默返回成功让模型以为命令执行过了。
     */
    object DeviceShell : Shell {
        override suspend fun run(command: String, cwd: String, timeoutMs: Long): ShellResult =
            ShellResult(command, stdout = "", stderr = NO_SHELL_MESSAGE, exitCode = NO_SHELL_EXIT_CODE)

        override fun killAll(): Unit = Unit

        private const val NO_SHELL_EXIT_CODE = 126
        private const val NO_SHELL_MESSAGE = "设备 Agent 不提供 shell（D36/D40）：请改用高层工具"
    }
}

/**
 * 默认能力来源：`CapabilityProbe` 在 main 上已被删除，恢复由 V3-06 rework 负责（PR #47 B1），
 * 本单不依赖它，也不假装探测到了能力——除 [Capability.WORKSPACE] 外一律如实报告 MISSING，
 * 等 V3-02 注入真实来源后由 [DeviceToolSetFactory] 换掉。
 */
object UnprobedCapabilities : CapabilityView {
    override fun stateOf(capability: Capability): CapabilityState? = when (capability) {
        Capability.WORKSPACE -> CapabilityState(capability, CapabilityStatus.GRANTED, effective = true)
        else -> CapabilityState(capability, CapabilityStatus.MISSING, effective = false, detail = UNPROBED)
    }

    private const val UNPROBED = "尚未接入能力探针"
}
