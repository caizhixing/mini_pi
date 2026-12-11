package com.mini.pi.device

import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityProbe
import com.mini.pi.shared.device.CapabilityState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 合并各 [CapabilityProbe] 的探测结果。同一能力被多个探针报告时靠前的探针优先；
 * 没被任何探针覆盖的能力不出现在 [states] 里，由调用方按 `MISSING` 处理。
 */
class CapabilityRegistry(probes: List<CapabilityProbe>) {
    private val probes = probes.toList()
    private val current = MutableStateFlow<Map<Capability, CapabilityState>>(emptyMap())
    val states: StateFlow<Map<Capability, CapabilityState>> = current.asStateFlow()
    private val refreshMutex = Mutex()

    suspend fun refresh() {
        refreshMutex.withLock {
            current.value = probes.flatMap { it.probe() }.reversed().associateBy { it.capability }
        }
    }
}
