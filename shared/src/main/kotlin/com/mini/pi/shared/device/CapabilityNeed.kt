package com.mini.pi.shared.device

/**
 * 工具失败时的结构化原因（contract §4 V3-10「缺能力返回结构化失败」/ FR-G G2）。
 * [capability] 非空即 `NEEDS_PERMISSION`：模型据此去说明要开哪个能力，而不是重试或崩溃。
 */
sealed interface CapabilityNeed {
    val capability: Capability?

    data object None : CapabilityNeed {
        override val capability: Capability? = null
    }

    data class Missing(override val capability: Capability) : CapabilityNeed

    /**
     * 能力已授予但当前不可用（无障碍 Service 未连接、SAF 树已失效等）。
     * 与 [Missing] 分开：用户看到的是「去开无障碍」，而不是「再授权一次」。
     */
    data class Ineffective(override val capability: Capability) : CapabilityNeed
}
