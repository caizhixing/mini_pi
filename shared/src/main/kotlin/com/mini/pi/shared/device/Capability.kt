package com.mini.pi.shared.device

/**
 * Android 侧可向用户申请的全部能力（contract §2.3）。枚举与状态放在纯 JVM 的 :shared，
 * Android 探针留在 :app，能力中心与设备工具共用这一份清单。
 */
enum class Capability {
    ACCESSIBILITY_OBSERVE,
    ACCESSIBILITY_ACT,
    POST_NOTIFICATIONS,
    NOTIFICATION_LISTENER,
    OVERLAY,
    WRITE_SETTINGS,
    INSTALL_PACKAGES,
    APP_QUERY,
    WORKSPACE,
    SAF_TREE,
}

enum class CapabilityStatus { GRANTED, MISSING, DENIED, NOT_APPLICABLE }

/**
 * [status] 是系统授权事实，[effective] 是本进程当前能否真正使用：
 * 授权了但 Service 未连接时两者分叉，工具必须按 [effective] 判断。
 */
data class CapabilityState(
    val capability: Capability,
    val status: CapabilityStatus,
    val effective: Boolean,
    val detail: String? = null,
)

fun interface CapabilityProbe {
    fun probe(): List<CapabilityState>
}
