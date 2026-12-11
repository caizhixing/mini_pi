package com.mini.pi.device

import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityProbe
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilityRegistryTest {
    private fun state(capability: Capability, effective: Boolean, detail: String? = null) =
        CapabilityState(capability, CapabilityStatus.GRANTED, effective, detail)

    @Test
    fun refreshMergesProbeResults() = runTest {
        val observeProbe = CapabilityProbe {
            listOf(state(Capability.ACCESSIBILITY_OBSERVE, effective = true))
        }
        val notificationProbe = CapabilityProbe {
            listOf(
                state(Capability.POST_NOTIFICATIONS, effective = false, detail = "未授予"),
                state(Capability.OVERLAY, effective = false),
            )
        }
        val registry = CapabilityRegistry(listOf(observeProbe, notificationProbe))

        assertTrue(registry.states.value.isEmpty())

        registry.refresh()

        val states = registry.states.value
        assertEquals(3, states.size)
        assertEquals(true, states.getValue(Capability.ACCESSIBILITY_OBSERVE).effective)
        assertEquals("未授予", states.getValue(Capability.POST_NOTIFICATIONS).detail)
    }

    @Test
    fun refreshReplacesPreviousSnapshot() = runTest {
        var connected = true
        val probe = CapabilityProbe {
            listOf(state(Capability.ACCESSIBILITY_ACT, effective = connected))
        }
        val registry = CapabilityRegistry(listOf(probe))
        registry.refresh()
        assertEquals(true, registry.states.value.getValue(Capability.ACCESSIBILITY_ACT).effective)

        connected = false
        registry.refresh()

        assertEquals(false, registry.states.value.getValue(Capability.ACCESSIBILITY_ACT).effective)
    }

    @Test
    fun firstProbeWinsForDuplicateCapability() = runTest {
        val first = CapabilityProbe { listOf(state(Capability.WORKSPACE, effective = true, detail = "first")) }
        val second = CapabilityProbe { listOf(state(Capability.WORKSPACE, effective = false, detail = "second")) }
        val registry = CapabilityRegistry(listOf(first, second))

        registry.refresh()

        assertEquals("first", registry.states.value.getValue(Capability.WORKSPACE).detail)
    }
}
