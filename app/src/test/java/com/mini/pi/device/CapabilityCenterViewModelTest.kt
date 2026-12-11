package com.mini.pi.device

import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityProbe
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilityCenterViewModelTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @Test
    fun states() {
        val registry = CapabilityRegistry(listOf(fixedProbe(allStates())))
        runBlocking { registry.refresh() }
        val viewModel = CapabilityCenterViewModel(registry = registry, scope = scope)
        val rows = viewModel.uiState.value.rows

        assertEquals(10, rows.size)
        assertEquals(Capability.entries.toList(), rows.map { it.capability })
        assertTrue(rows.all { it.title.isNotBlank() })

        assertRow(
            row = viewModel.row(Capability.ACCESSIBILITY_OBSERVE),
            granted = true,
            effective = true,
            nextStep = false,
        )
        assertRow(
            row = viewModel.row(Capability.ACCESSIBILITY_ACT),
            granted = true,
            effective = false,
            nextStep = true,
        )
        assertRow(
            row = viewModel.row(Capability.POST_NOTIFICATIONS),
            granted = false,
            effective = false,
            nextStep = true,
        )
        assertRow(
            row = viewModel.row(Capability.INSTALL_PACKAGES),
            granted = false,
            effective = true,
            nextStep = false,
        )
        assertTrue(viewModel.row(Capability.ACCESSIBILITY_OBSERVE).opensSettings)
        assertFalse(viewModel.row(Capability.APP_QUERY).opensSettings)
        assertFalse(viewModel.row(Capability.WORKSPACE).opensSettings)
    }

    @Test
    fun refreshOnResume() {
        var notificationGranted = false
        var probeCalls = 0
        val probe = CapabilityProbe {
            probeCalls += 1
            states(
                Capability.POST_NOTIFICATIONS to if (notificationGranted) {
                    granted(Capability.POST_NOTIFICATIONS)
                } else {
                    missing(Capability.POST_NOTIFICATIONS)
                },
            )
        }
        val registry = CapabilityRegistry(listOf(probe))
        val viewModel = CapabilityCenterViewModel(registry = registry, scope = scope)
        runBlocking { registry.refresh() }
        assertEquals(1, probeCalls)
        assertFalse(viewModel.row(Capability.POST_NOTIFICATIONS).effective)

        notificationGranted = true
        viewModel.onResume()

        assertEquals(2, probeCalls)
        assertTrue(viewModel.row(Capability.POST_NOTIFICATIONS).granted)
        assertTrue(viewModel.row(Capability.POST_NOTIFICATIONS).effective)
    }

    @Test
    fun blocksTask() {
        var allowedCalls = 0
        val registry = CapabilityRegistry(listOf(fixedProbe(allStates())))
        runBlocking { registry.refresh() }
        val viewModel = CapabilityCenterViewModel(
            registry = registry,
            scope = scope,
            gate = TaskStartGate,
            onTaskAllowed = { allowedCalls += 1 },
        )

        val decision = viewModel.startTask()

        assertTrue(decision is TaskStartDecision.Needs)
        val needed = (decision as TaskStartDecision.Needs).state
        assertEquals(Capability.POST_NOTIFICATIONS, needed.capability)
        assertEquals(CapabilityStatus.DENIED, needed.status)
        assertEquals(needed, viewModel.uiState.value.blockedStart)
        assertEquals(0, allowedCalls)
    }

    private fun assertRow(
        row: CapabilityRow,
        granted: Boolean,
        effective: Boolean,
        nextStep: Boolean,
    ) {
        assertEquals(granted, row.granted)
        assertEquals(effective, row.effective)
        if (nextStep) {
            assertNotNull(row.nextStep)
        } else {
            assertNull(row.nextStep)
        }
    }

    private fun fixedProbe(states: List<CapabilityState>): CapabilityProbe = CapabilityProbe { states }

    private fun allStates(): List<CapabilityState> = listOf(
        granted(Capability.ACCESSIBILITY_OBSERVE),
        granted(Capability.ACCESSIBILITY_ACT, effective = false),
        missing(Capability.POST_NOTIFICATIONS, status = CapabilityStatus.DENIED),
        granted(Capability.NOTIFICATION_LISTENER),
        missing(Capability.OVERLAY),
        missing(Capability.WRITE_SETTINGS),
        capabilityState(Capability.INSTALL_PACKAGES, CapabilityStatus.NOT_APPLICABLE, effective = true),
        granted(Capability.APP_QUERY),
        granted(Capability.WORKSPACE),
        missing(Capability.SAF_TREE),
    )

    private fun states(vararg entries: Pair<Capability, CapabilityState>): List<CapabilityState> =
        entries.map { it.second }

    private fun granted(capability: Capability, effective: Boolean = true): CapabilityState =
        capabilityState(capability, CapabilityStatus.GRANTED, effective)

    private fun missing(
        capability: Capability,
        status: CapabilityStatus = CapabilityStatus.MISSING,
    ): CapabilityState = capabilityState(capability, status, effective = false)

    private fun capabilityState(
        capability: Capability,
        status: CapabilityStatus,
        effective: Boolean,
    ): CapabilityState = CapabilityState(capability, status, effective)

    private fun CapabilityCenterViewModel.row(capability: Capability): CapabilityRow =
        uiState.value.rows.single { it.capability == capability }
}
