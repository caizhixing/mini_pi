package com.mini.pi.device

import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskStartGateTest {
    @Test
    fun denied() {
        val decision = TaskStartGate.evaluate(hasNotificationPermission = false)
        assertTrue(decision is TaskStartDecision.Needs)
        if (decision is TaskStartDecision.Needs) {
            assertEquals(Capability.POST_NOTIFICATIONS, decision.state.capability)
            assertEquals(CapabilityStatus.MISSING, decision.state.status)
            assertFalse(decision.state.effective)
        }
    }

    @Test
    fun allowed() {
        assertEquals(TaskStartDecision.Allowed, TaskStartGate.evaluate(hasNotificationPermission = true))
    }

    @Test
    fun deniedStatusComesFromProbe() {
        val decision = TaskStartGate.evaluate(
            hasNotificationPermission = false,
            status = CapabilityStatus.DENIED,
        )
        assertTrue(decision is TaskStartDecision.Needs)
        if (decision is TaskStartDecision.Needs) {
            assertEquals(CapabilityStatus.DENIED, decision.state.status)
        }
    }

    @Test
    fun deniedDetailComesFromProbe() {
        val decision = TaskStartGate.evaluate(
            hasNotificationPermission = false,
            status = CapabilityStatus.GRANTED,
            detail = "通知权限已授予，但通知已在系统设置中关闭",
        )
        assertTrue(decision is TaskStartDecision.Needs)
        if (decision is TaskStartDecision.Needs) {
            assertEquals(CapabilityStatus.GRANTED, decision.state.status)
            assertEquals("通知权限已授予，但通知已在系统设置中关闭", decision.state.detail)
        }
    }
}
