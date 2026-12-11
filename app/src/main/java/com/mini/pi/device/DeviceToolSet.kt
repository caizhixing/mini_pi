package com.mini.pi.device

import com.mini.pi.core.Shell
import com.mini.pi.core.ShellResult
import com.mini.pi.core.Workspace
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import com.mini.pi.shared.device.CapabilityView
import com.mini.pi.shared.device.DeviceToolSetCore
import com.mini.pi.shared.domain.ToolGateProvider

/**
 * Android 侧设备 Agent 的工具集（contract §4 V3-10 / D40）。
 * 工具内容来自 :shared 的 [DeviceToolSetCore]；这里只把 Android 侧的三件依赖塞进去，
 * 默认只含 `read`/`write`/`ls`/`device_capabilities`，不含 `bash`/`edit`。
 */
object DeviceToolSet {
    fun create(
        workspace: Workspace,
        capabilitySource: CapabilityView,
        gateProvider: ToolGateProvider,
    ): List<AgentTool> = DeviceToolSetCore.assemble(workspace, DeviceShell, gateProvider, capabilitySource)

    fun names(): List<String> = DeviceToolSetCore.names()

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
