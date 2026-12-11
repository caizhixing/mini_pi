package com.mini.pi.device

import android.app.PendingIntent
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DeviceIntentsTest {
    @Test
    fun contractConstantsAreLiteral() {
        assertEquals("com.mini.pi.action.SEND_TASK", DeviceIntents.ACTION_SEND_TASK)
        assertEquals("com.mini.pi.action.STOP_TASK", DeviceIntents.ACTION_STOP_TASK)
        assertEquals("com.mini.pi.action.CONFIRM_ALLOW", DeviceIntents.ACTION_CONFIRM_ALLOW)
        assertEquals("com.mini.pi.action.CONFIRM_DENY", DeviceIntents.ACTION_CONFIRM_DENY)
        assertEquals("com.mini.pi.action.OPEN_APP", DeviceIntents.ACTION_OPEN_APP)
        assertEquals("com.mini.pi.action.TILE_TOGGLE", DeviceIntents.ACTION_TILE_TOGGLE)
        assertEquals("com.mini.pi.extra.TEXT", DeviceIntents.EXTRA_TEXT)
        assertEquals("com.mini.pi.extra.REQUEST_ID", DeviceIntents.EXTRA_REQUEST_ID)
        assertEquals("com.mini.pi.extra.TASK_ID", DeviceIntents.EXTRA_TASK_ID)
        assertEquals("com.mini.pi.device.AgentService", DeviceIntents.AGENT_SERVICE_CLASS_NAME)
    }

    @Test
    fun sendTaskIntent() {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val spec = SendTaskIntent.compose(text = "给妈妈买花", flags = flags)

        assertEquals(DeviceIntents.ACTION_SEND_TASK, spec.action)
        assertEquals("com.mini.pi.device.AgentService", spec.targetClassName)
        assertEquals(DeviceIntents.EXTRA_TEXT, spec.resultKey)
        assertEquals(mapOf(DeviceIntents.EXTRA_TEXT to "给妈妈买花"), spec.extras)
        assertEquals(flags, spec.flags)
    }

    @Test
    fun agentServiceNotImplementedYet() {
        assertFalse(
            "V3-04 才实现 AgentService，本单不得为它建空 Service",
            File("src/main/java/com/mini/pi/device/AgentService.kt").exists(),
        )
    }
}
