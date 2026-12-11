package com.mini.pi.device

import com.mini.pi.shared.device.Capability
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
        connectionState.connect(SERVICE_ID)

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
        connectionState.connect(SERVICE_ID)
        connectionState.disconnect(SERVICE_ID)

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
        connectionState.connect("old")
        connectionState.connect("new")
        connectionState.disconnect("old")

        assertTrue(connectionState.isConnected)
        assertTrue(AccessibilityCapabilityProbe(AccessibilityEnabledSource { true }, connectionState)
            .probe().all { it.effective })
    }

    private companion object {
        const val SERVICE_ID = "PicoAccessibilityService@1"
        val ACCESSIBILITY_CAPABILITIES = listOf(Capability.ACCESSIBILITY_OBSERVE, Capability.ACCESSIBILITY_ACT)
    }
}
