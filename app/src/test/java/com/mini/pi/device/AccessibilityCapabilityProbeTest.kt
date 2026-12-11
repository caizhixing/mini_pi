package com.mini.pi.device

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityProbe
import com.mini.pi.shared.device.CapabilityStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityCapabilityProbeTest {
    @Test
    fun offWhenServiceDisabled() {
        val probe = AccessibilityCapabilityProbe(
            enabledSource = AccessibilityEnabledSource { false },
            connectionState = AccessibilityConnectionState(),
        )

        val states = probe.probe()

        assertEquals(ACCESSIBILITY_CAPABILITIES, states.map { it.capability })
        states.forEach { state ->
            assertEquals(CapabilityStatus.MISSING, state.status)
            assertFalse(state.effective)
        }
    }

    @Test
    fun onWhenConnected() {
        val connectionState = AccessibilityConnectionState()
        val probe = AccessibilityCapabilityProbe(AccessibilityEnabledSource { true }, connectionState)
        connectionState.connect(FakeService())

        val states = probe.probe()

        assertEquals(ACCESSIBILITY_CAPABILITIES, states.map { it.capability })
        states.forEach { state ->
            assertEquals(CapabilityStatus.GRANTED, state.status)
            assertTrue(state.effective)
        }
    }

    @Test
    fun offAfterInterrupt() {
        val connectionState = AccessibilityConnectionState()
        val probe = AccessibilityCapabilityProbe(AccessibilityEnabledSource { true }, connectionState)
        val service = FakeService()
        connectionState.connect(service)
        connectionState.disconnect(service)

        val states = probe.probe()

        states.forEach { state ->
            assertEquals(CapabilityStatus.GRANTED, state.status)
            assertFalse(state.effective)
        }
        assertFalse(connectionState.isConnected)
    }

    @Test
    fun staleServiceCannotDropNewerConnection() {
        val connectionState = AccessibilityConnectionState()
        val probe = AccessibilityCapabilityProbe(AccessibilityEnabledSource { true }, connectionState)
        val oldService = FakeService()
        val newService = FakeService()
        connectionState.connect(oldService)
        connectionState.connect(newService)
        connectionState.disconnect(oldService)

        assertTrue(connectionState.isConnected)
        assertTrue(probe.probe().all { it.effective })
    }

    @Test
    fun probeImplementsRegistryProbe() {
        val probe: CapabilityProbe = AccessibilityCapabilityProbe(
            enabledSource = AccessibilityEnabledSource { false },
            connectionState = AccessibilityConnectionState(),
        )

        assertEquals(probe.probe(), listOf(probe).map { it.probe() }.single())
    }

    private class FakeService : AccessibilityService() {
        override fun onServiceConnected() = Unit

        override fun onInterrupt() = Unit

        override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    }

    private companion object {
        val ACCESSIBILITY_CAPABILITIES = listOf(Capability.ACCESSIBILITY_OBSERVE, Capability.ACCESSIBILITY_ACT)
    }
}
