package com.mini.pi.device

import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityProbe
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import com.mini.pi.shared.device.CapabilityView
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class CapabilityRegistry(
    probes: List<CapabilityProbe>,
    private val probeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val probes: List<CapabilityProbe> = probes.toList()
    private val mutex = Mutex()
    private val emptyStates: Map<Capability, CapabilityState> = Capability.entries.associateWith { capability ->
        CapabilityState(capability = capability, status = CapabilityStatus.MISSING, effective = false)
    }
    private val _states = MutableStateFlow(emptyStates)
    val states: StateFlow<Map<Capability, CapabilityState>> = _states.asStateFlow()

    suspend fun refresh() {
        withContext(probeDispatcher) {
            mutex.withLock {
                val merged = emptyStates.toMutableMap()
                probes.forEach { probe ->
                    probeOrEmpty(probe).forEach { state ->
                        if (merged.containsKey(state.capability)) merged[state.capability] = state
                    }
                }
                _states.value = merged.toMap()
            }
        }
    }

    private fun probeOrEmpty(probe: CapabilityProbe): List<CapabilityState> = try {
        probe.probe()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        emptyList()
    }
}

class CapabilityRegistryView(private val registry: CapabilityRegistry) : CapabilityView {
    override fun stateOf(capability: Capability): CapabilityState? = registry.states.value[capability]
}
