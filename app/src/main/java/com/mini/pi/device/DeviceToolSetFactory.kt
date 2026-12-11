package com.mini.pi.device

import com.mini.pi.core.Workspace
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import com.mini.pi.shared.device.CapabilityView
import com.mini.pi.shared.domain.ToolGateProvider

/**
 * AppContainer 唯一的设备侧装配入口（contract §4 V3-10 第一条：容器只经这里造工具集）。
 * 依赖显式传入、不碰 Context，JVM 单测可整体替换成假 Workspace / 假 gate，
 * 不必为了断言接线去起 Android 运行时。
 */
object DeviceToolSetFactory {
    fun create(
        workspace: Workspace,
        capabilities: CapabilityView?,
        gateProvider: ToolGateProvider,
    ): List<AgentTool> = DeviceToolSet.create(workspace, capabilities ?: UnprobedCapabilities, gateProvider)

    fun capabilities(source: CapabilityView?): CapabilityView = source ?: UnprobedCapabilities

    fun names(): List<String> = DeviceToolSet.names()

    /** Android 的 workspace 是 filesDir 下的私有目录，没有可申请的存储权限（D41），恒可用。 */
    fun workspaceState(): CapabilityState =
        CapabilityState(Capability.WORKSPACE, CapabilityStatus.GRANTED, effective = true)
}
