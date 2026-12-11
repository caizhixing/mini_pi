package com.mini.pi.shared.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilityStateTest {
    @Test
    fun capabilityContainsTenValues() {
        val expected = setOf(
            "ACCESSIBILITY_OBSERVE",
            "ACCESSIBILITY_ACT",
            "POST_NOTIFICATIONS",
            "NOTIFICATION_LISTENER",
            "OVERLAY",
            "WRITE_SETTINGS",
            "INSTALL_PACKAGES",
            "APP_QUERY",
            "WORKSPACE",
            "SAF_TREE",
        )
        assertEquals(10, Capability.entries.size)
        assertEquals(expected, Capability.entries.map { it.name }.toSet())
    }

    @Test
    fun effectiveCanDifferFromGranted() {
        val grantedButInactive = CapabilityState(
            capability = Capability.ACCESSIBILITY_OBSERVE,
            status = CapabilityStatus.GRANTED,
            effective = false,
            detail = "无障碍服务未连接",
        )

        assertEquals(CapabilityStatus.GRANTED, grantedButInactive.status)
        assertEquals(false, grantedButInactive.effective)
        assertEquals("无障碍服务未连接", grantedButInactive.detail)
        assertTrue(grantedButInactive != grantedButInactive.copy(effective = true))
    }

    @Test
    fun statusDefaultDetailIsNull() {
        val state = CapabilityState(Capability.SAF_TREE, CapabilityStatus.MISSING, effective = false)

        assertNull(state.detail)
        assertEquals(CapabilityStatus.MISSING, state.status)
    }

    @Test
    fun capabilityStatusCoversFourValues() {
        assertEquals(
            listOf("GRANTED", "MISSING", "DENIED", "NOT_APPLICABLE"),
            CapabilityStatus.entries.map { it.name },
        )
    }
}
