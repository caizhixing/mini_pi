package com.mini.pi.shared.device

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.Shell
import com.mini.pi.core.Workspace
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.core.tool.DefaultTools
import com.mini.pi.shared.domain.ToolGateProvider

/**
 * 设备 Agent 的工具集（contract §4 V3-10）：core 的 `read`/`write`/`ls`（只作用 App 私有 workspace，D41）
 * + 只读的 `device_capabilities`。默认不注册 `bash`/`edit`（D40）。放在 :shared 纯 JVM，
 * :app 的 `DeviceToolSet` 只是把 Android 的 Workspace / 能力视图 / 确认入口塞进来。
 *
 * [needs] 只用于报告能力缺口：缺 `WORKSPACE` 时文件工具返回 `NEEDS_PERMISSION`，
 * 而不是让路径越界的错误把「没授权」说成「路径被拒绝」。
 */
object DeviceToolSetCore {
    fun assemble(
        workspace: Workspace,
        shell: Shell,
        gateProvider: ToolGateProvider,
        needs: CapabilityView,
    ): List<AgentTool> {
        val defaults = DefaultTools.create(workspace, shell, ALWAYS_ALLOW)
        return listOf(
            CapabilityCheckedTool(confirmed(defaults, DeviceToolName.READ, gateProvider), needs),
            CapabilityCheckedTool(confirmed(defaults, DeviceToolName.WRITE, gateProvider), needs),
            CapabilityCheckedTool(confirmed(defaults, DeviceToolName.LS, gateProvider), needs),
            DeviceCapabilitiesTool(needs),
        )
    }

    fun names(): List<String> = listOf(
        DeviceToolName.READ.toolName,
        DeviceToolName.WRITE.toolName,
        DeviceToolName.LS.toolName,
        DeviceToolName.DEVICE_CAPABILITIES.toolName,
    )

    private fun confirmed(
        defaults: List<AgentTool>,
        name: DeviceToolName,
        gateProvider: ToolGateProvider,
    ): AgentTool {
        val delegate = defaults.single { it.spec.name == name.toolName }
        return if (name.requiresConfirmation) ConfirmedTool(delegate, gateProvider.gateFor(name.toolName)) else delegate
    }

    // DefaultTools.create 的 gate 只有 BashTool 使用，设备集不含 bash，故恒 ALLOW。
    private val ALWAYS_ALLOW = ConfirmationGate { ConfirmationDecision.ALLOW }
}
