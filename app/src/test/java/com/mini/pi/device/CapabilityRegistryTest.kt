package com.mini.pi.device

import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityProbe
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilityRegistryTest {
    @Test
    fun aggregatesProbeStatesAndFillsMissingCapabilities() = runBlocking {
        val registry = CapabilityRegistry(
            listOf(
                CapabilityProbe {
                    listOf(
                        CapabilityState(
                            capability = Capability.ACCESSIBILITY_OBSERVE,
                            status = CapabilityStatus.GRANTED,
                            effective = true,
                        ),
                    )
                },
                CapabilityProbe {
                    listOf(
                        CapabilityState(
                            capability = Capability.POST_NOTIFICATIONS,
                            status = CapabilityStatus.DENIED,
                            effective = false,
                        ),
                    )
                },
            ),
        )

        registry.refresh()

        val states = registry.states.value
        assertEquals(10, states.size)
        assertTrue(states.getValue(Capability.ACCESSIBILITY_OBSERVE).effective)
        assertEquals(CapabilityStatus.DENIED, states.getValue(Capability.POST_NOTIFICATIONS).status)
        assertEquals(CapabilityStatus.MISSING, states.getValue(Capability.SAF_TREE).status)
        assertFalse(states.getValue(Capability.SAF_TREE).effective)
    }

    @Test
    fun throwingProbeDoesNotDiscardOtherProbesOrCrash() = runBlocking {
        var calls = 0
        val registry = CapabilityRegistry(
            listOf(
                CapabilityProbe {
                    calls += 1
                    throw IllegalStateException("probe failed")
                },
                CapabilityProbe { listOf(granted(Capability.WORKSPACE)) },
            ),
        )

        registry.refresh()
        registry.refresh()

        assertEquals(2, calls)
        val workspace = registry.states.value.getValue(Capability.WORKSPACE)
        assertTrue(workspace.effective)
        assertNotNull(registry.states.value[Capability.POST_NOTIFICATIONS])
    }

    @Test
    fun refreshIsIdempotent() = runBlocking {
        val registry = CapabilityRegistry(
            listOf(CapabilityProbe { listOf(granted(Capability.NOTIFICATION_LISTENER)) }),
        )

        registry.refresh()
        val first = registry.states.value
        registry.refresh()
        val second = registry.states.value

        assertEquals(first, second)
        assertEquals(CapabilityStatus.GRANTED, second.getValue(Capability.NOTIFICATION_LISTENER).status)
    }

    @Test
    fun duplicateReportsResolveToLastProbe() = runBlocking {
        val registry = CapabilityRegistry(
            listOf(
                CapabilityProbe {
                    listOf(
                        CapabilityState(Capability.OVERLAY, CapabilityStatus.MISSING, effective = false),
                    )
                },
                CapabilityProbe {
                    listOf(
                        CapabilityState(Capability.OVERLAY, CapabilityStatus.GRANTED, effective = true),
                    )
                },
            ),
        )

        registry.refresh()

        assertTrue(registry.states.value.getValue(Capability.OVERLAY).effective)
    }

    private fun granted(capability: Capability): CapabilityState =
        CapabilityState(capability = capability, status = CapabilityStatus.GRANTED, effective = true)
}
