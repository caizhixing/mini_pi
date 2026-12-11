package com.mini.pi.device

import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus

sealed interface TaskStartDecision {
    data object Allowed : TaskStartDecision
    data class Needs(val state: CapabilityState) : TaskStartDecision
}

/**
 * D37：POST_NOTIFICATIONS 是任务启动硬门槛。本单只拒绝并返回缺失能力，
 * 不启动 Service、不弹申请（申请流程留给后续引导单）。
 */
object TaskStartGate {
    fun evaluate(
        hasNotificationPermission: Boolean,
        status: CapabilityStatus = CapabilityStatus.MISSING,
        detail: String = "notification permission required before task start",
    ): TaskStartDecision =
        if (hasNotificationPermission) {
            TaskStartDecision.Allowed
        } else {
            TaskStartDecision.Needs(
                CapabilityState(
                    capability = Capability.POST_NOTIFICATIONS,
                    status = status,
                    effective = false,
                    detail = detail,
                ),
            )
        }
}
