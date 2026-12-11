package com.mini.pi.device

import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CapabilityRow(
    val capability: Capability,
    val title: String,
    val granted: Boolean,
    val effective: Boolean,
    val nextStep: String?,
    val opensSettings: Boolean,
)

data class CapabilityCenterUiState(
    val rows: List<CapabilityRow> = emptyList(),
    val blockedStart: CapabilityState? = null,
)

class CapabilityCenterViewModel(
    private val registry: CapabilityRegistry,
    private val scope: CoroutineScope,
    private val gate: TaskStartGate = TaskStartGate,
    private val onTaskAllowed: () -> Unit = {},
) {
    private val _uiState = MutableStateFlow(
        CapabilityCenterUiState(rows = buildRows(registry.states.value)),
    )
    val uiState: StateFlow<CapabilityCenterUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            registry.states.collect { states ->
                _uiState.update { current -> current.copy(rows = buildRows(states)) }
            }
        }
    }

    fun onResume() {
        scope.launch { registry.refresh() }
    }

    fun startTask(): TaskStartDecision {
        val notification = registry.states.value[Capability.POST_NOTIFICATIONS]
            ?: CapabilityState(
                capability = Capability.POST_NOTIFICATIONS,
                status = CapabilityStatus.MISSING,
                effective = false,
            )
        val decision = gate.evaluate(
            hasNotificationPermission = notification.effective,
            status = notification.status,
            detail = notification.detail ?: blockedDetail(notification.status),
        )
        when (decision) {
            is TaskStartDecision.Allowed -> {
                _uiState.update { it.copy(blockedStart = null) }
                onTaskAllowed()
            }

            is TaskStartDecision.Needs -> {
                _uiState.update { it.copy(blockedStart = decision.state) }
            }
        }
        return decision
    }
}

private fun blockedDetail(status: CapabilityStatus): String =
    if (status == CapabilityStatus.GRANTED) {
        "通知权限已授予，但通知开关已关闭"
    } else {
        "通知权限未授予"
    }

private fun buildRows(states: Map<Capability, CapabilityState>): List<CapabilityRow> =
    Capability.entries.map { capability ->
        val state = states[capability] ?: CapabilityState(
            capability = capability,
            status = CapabilityStatus.MISSING,
            effective = false,
        )
        CapabilityRow(
            capability = capability,
            title = titleOf(capability),
            granted = state.status == CapabilityStatus.GRANTED,
            effective = state.effective,
            nextStep = if (state.effective) null else nextStepOf(capability),
            opensSettings = opensSettings(capability),
        )
    }

private fun titleOf(capability: Capability): String = when (capability) {
    Capability.ACCESSIBILITY_OBSERVE -> "观察屏幕"
    Capability.ACCESSIBILITY_ACT -> "操作屏幕"
    Capability.POST_NOTIFICATIONS -> "通知权限"
    Capability.NOTIFICATION_LISTENER -> "通知监听"
    Capability.OVERLAY -> "悬浮窗"
    Capability.WRITE_SETTINGS -> "修改系统设置"
    Capability.INSTALL_PACKAGES -> "安装应用"
    Capability.APP_QUERY -> "应用列表"
    Capability.WORKSPACE -> "工作区"
    Capability.SAF_TREE -> "文件目录"
}

private fun nextStepOf(capability: Capability): String = when (capability) {
    Capability.ACCESSIBILITY_OBSERVE,
    Capability.ACCESSIBILITY_ACT,
    -> "在系统设置中开启 MiniPi 无障碍服务"

    Capability.POST_NOTIFICATIONS -> "在应用通知设置中允许通知"
    Capability.NOTIFICATION_LISTENER -> "开启 MiniPi 的通知使用权"
    Capability.OVERLAY -> "允许 MiniPi 显示在其他应用上层"
    Capability.WRITE_SETTINGS -> "允许 MiniPi 修改系统设置"
    Capability.INSTALL_PACKAGES -> "允许 MiniPi 安装未知来源应用"
    Capability.APP_QUERY -> "当前安装包未声明应用查询权限，需重新安装正确版本"
    Capability.WORKSPACE -> "工作区不可用，请重新启动 MiniPi"
    Capability.SAF_TREE -> "选择一个可读写的目录"
}

private fun opensSettings(capability: Capability): Boolean = when (capability) {
    Capability.APP_QUERY,
    Capability.WORKSPACE,
    -> false

    else -> true
}
