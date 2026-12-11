package com.mini.pi.shared.device

fun interface CapabilityView {
    fun stateOf(capability: Capability): CapabilityState?
}

/**
 * 工具按 [effective] 判断，不按 [CapabilityStatus]：无障碍勾选了但 Service 被 OEM 杀掉时
 * `GRANTED + effective=false`，工具仍须拒绝（PRD §3.1）。
 */
fun CapabilityView.needFor(capability: Capability): CapabilityNeed {
    val state = stateOf(capability) ?: return CapabilityNeed.Missing(capability)
    if (state.effective) return CapabilityNeed.None
    return when (state.status) {
        CapabilityStatus.MISSING, CapabilityStatus.DENIED -> CapabilityNeed.Missing(capability)
        CapabilityStatus.GRANTED, CapabilityStatus.NOT_APPLICABLE -> CapabilityNeed.Ineffective(capability)
    }
}
