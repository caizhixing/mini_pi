package com.mini.pi.device

import android.os.Build
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityProbe
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeCapabilitySources : CapabilitySources {
    var notificationsGrantedValue: Boolean = true
    var notificationsEnabledValue: Boolean = true
    var notificationListenerValue: Boolean = true
    var overlayValue: Boolean = true
    var writeSettingsValue: Boolean = true
    var installValue: Boolean = true
    var appQueryValue: Boolean = true
    var workspaceValue: Boolean = true
    var safValue: Boolean = true
    var throwOverlay: Boolean = false
    var notificationsGrantedCalls: Int = 0
    var installCalls: Int = 0

    override fun notificationsGranted(): Boolean {
        notificationsGrantedCalls++
        return notificationsGrantedValue
    }

    override fun notificationsEnabled(): Boolean = notificationsEnabledValue

    override fun notificationListenerEnabled(): Boolean = notificationListenerValue

    override fun overlayGranted(): Boolean {
        if (throwOverlay) error("overlay source failed")
        return overlayValue
    }

    override fun writeSettingsGranted(): Boolean = writeSettingsValue

    override fun installGranted(): Boolean {
        installCalls++
        return installValue
    }

    override fun appQueryGranted(): Boolean = appQueryValue

    override fun workspaceGranted(): Boolean = workspaceValue

    override fun safGranted(): Boolean = safValue
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlatformCapabilityProbeTest {
    @Test
    fun notificationBeforeApi33UsesSystemSwitch() {
        val sources = FakeCapabilitySources().apply {
            notificationsEnabledValue = false
            notificationsGrantedValue = false
        }
        val probe = PlatformCapabilityProbe(sources, Build.VERSION_CODES.S_V2)
        val state = stateOf(probe, Capability.POST_NOTIFICATIONS)

        assertEquals(CapabilityStatus.GRANTED, state.status)
        assertEquals(false, state.effective)
        assertEquals("通知已在系统设置中关闭", state.detail)
        assertEquals(0, sources.notificationsGrantedCalls)
    }

    @Test
    fun notificationBeforeApi33EnabledIsEffective() {
        val sources = FakeCapabilitySources().apply {
            notificationsEnabledValue = true
            notificationsGrantedValue = false
        }
        val probe = PlatformCapabilityProbe(sources, Build.VERSION_CODES.S_V2)
        val state = stateOf(probe, Capability.POST_NOTIFICATIONS)

        assertEquals(CapabilityStatus.GRANTED, state.status)
        assertTrue(state.effective)
        assertNull(state.detail)
    }

    @Test
    fun notificationFromApi33NeedsPermissionAndSwitch() {
        val denied = FakeCapabilitySources().apply {
            notificationsGrantedValue = false
            notificationsEnabledValue = true
        }
        val deniedState = stateOf(
            PlatformCapabilityProbe(denied, Build.VERSION_CODES.TIRAMISU),
            Capability.POST_NOTIFICATIONS,
        )
        assertEquals(CapabilityStatus.DENIED, deniedState.status)
        assertEquals(false, deniedState.effective)
        assertEquals("通知权限未授予", deniedState.detail)

        val switchedOff = FakeCapabilitySources().apply {
            notificationsGrantedValue = true
            notificationsEnabledValue = false
        }
        val switchedOffState = stateOf(
            PlatformCapabilityProbe(switchedOff, Build.VERSION_CODES.TIRAMISU),
            Capability.POST_NOTIFICATIONS,
        )
        assertEquals(CapabilityStatus.GRANTED, switchedOffState.status)
        assertEquals(false, switchedOffState.effective)
        assertEquals("通知权限已授予，但通知已在系统设置中关闭", switchedOffState.detail)

        val enabled = FakeCapabilitySources().apply {
            notificationsGrantedValue = true
            notificationsEnabledValue = true
        }
        val enabledState = stateOf(
            PlatformCapabilityProbe(enabled, Build.VERSION_CODES.UPSIDE_DOWN_CAKE),
            Capability.POST_NOTIFICATIONS,
        )
        assertEquals(CapabilityStatus.GRANTED, enabledState.status)
        assertTrue(enabledState.effective)
        assertNull(enabledState.detail)
    }

    @Test
    fun installIsNotApplicableBeforeApi26() {
        val sources = FakeCapabilitySources().apply { installValue = false }
        val state = stateOf(
            PlatformCapabilityProbe(sources, Build.VERSION_CODES.N),
            Capability.INSTALL_PACKAGES,
        )

        assertEquals(CapabilityStatus.NOT_APPLICABLE, state.status)
        assertTrue(state.effective)
        assertEquals(0, sources.installCalls)
    }

    @Test
    fun installUsesSourceFromApi26() {
        val sources = FakeCapabilitySources().apply { installValue = false }
        val missing = stateOf(
            PlatformCapabilityProbe(sources, Build.VERSION_CODES.O),
            Capability.INSTALL_PACKAGES,
        )
        assertEquals(CapabilityStatus.MISSING, missing.status)
        assertEquals(false, missing.effective)

        sources.installValue = true
        val granted = stateOf(
            PlatformCapabilityProbe(sources, Build.VERSION_CODES.O),
            Capability.INSTALL_PACKAGES,
        )
        assertEquals(CapabilityStatus.GRANTED, granted.status)
        assertTrue(granted.effective)
    }

    @Test
    fun grantBasedCapabilitiesFollowSources() {
        val sources = FakeCapabilitySources().apply {
            notificationListenerValue = true
            overlayValue = false
            writeSettingsValue = true
            appQueryValue = false
            workspaceValue = false
            safValue = true
        }
        val probe = PlatformCapabilityProbe(sources, Build.VERSION_CODES.TIRAMISU)

        assertGranted(probe, Capability.NOTIFICATION_LISTENER, true)
        assertGranted(probe, Capability.OVERLAY, false)
        assertGranted(probe, Capability.WRITE_SETTINGS, true)
        assertGranted(probe, Capability.APP_QUERY, false)
        assertGranted(probe, Capability.WORKSPACE, false)
        assertGranted(probe, Capability.SAF_TREE, true)
    }

    @Test
    fun throwingSourceFallsBackToMissingWithoutDroppingOthers() {
        val sources = FakeCapabilitySources().apply {
            throwOverlay = true
            notificationsEnabledValue = true
        }
        val probe = PlatformCapabilityProbe(sources, Build.VERSION_CODES.TIRAMISU)

        assertGranted(probe, Capability.OVERLAY, false)
        assertGranted(probe, Capability.POST_NOTIFICATIONS, true)
        assertEquals(8, probe.probe().size)
    }

    @Test
    fun probeCoversEveryPlatformCapability() {
        val states = PlatformCapabilityProbe(FakeCapabilitySources(), Build.VERSION_CODES.TIRAMISU).probe()

        assertEquals(
            setOf(
                Capability.POST_NOTIFICATIONS,
                Capability.NOTIFICATION_LISTENER,
                Capability.OVERLAY,
                Capability.WRITE_SETTINGS,
                Capability.INSTALL_PACKAGES,
                Capability.APP_QUERY,
                Capability.WORKSPACE,
                Capability.SAF_TREE,
            ),
            states.map { it.capability }.toSet(),
        )
    }

    @Test
    fun refreshWithPlatformProbeIsIdempotent() = runTest {
        var probes = 0
        val platform = PlatformCapabilityProbe(FakeCapabilitySources(), Build.VERSION_CODES.TIRAMISU)
        val source = CapabilityProbe {
            probes++
            platform.probe()
        }
        val registry = CapabilityRegistry(
            probes = listOf(source),
            probeDispatcher = StandardTestDispatcher(testScheduler),
        )

        registry.refresh()
        val first = registry.states.value
        registry.refresh()
        val second = registry.states.value

        assertEquals(first, second)
        assertEquals(2, probes)
        assertEquals(Capability.entries.toSet(), first.keys)
        assertEquals(10, first.size)
    }

    private fun stateOf(probe: CapabilityProbe, capability: Capability): CapabilityState =
        probe.probe().first { it.capability == capability }

    private fun assertGranted(probe: CapabilityProbe, capability: Capability, expected: Boolean) {
        val state = stateOf(probe, capability)
        assertEquals(expected, state.effective)
        assertEquals(
            if (expected) CapabilityStatus.GRANTED else CapabilityStatus.MISSING,
            state.status,
        )
    }
}
