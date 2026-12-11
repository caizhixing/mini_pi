package com.mini.pi.device

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationStateTest {
    @Test
    fun idleRequiresPermission() {
        assertNull(NotificationPlan.idle(hasPermission = false, hint = HINT, pendingIntentFlags = 0))

        val plan = NotificationPlan.idle(hasPermission = true, hint = HINT, pendingIntentFlags = 0)
        assertNotNull(plan)
        plan ?: return
        assertEquals(NotificationChannels.IDLE, plan.channelId)
        assertEquals(NotificationIds.IDLE_OR_TASK, plan.notificationId)
        assertTrue(plan.ongoing)
        assertTrue(plan.onlyAlertOnce)
        assertEquals(NotificationLevel.LOW, plan.level)
        assertEquals(HINT, plan.remoteInputHint)
        assertEquals(DeviceIntents.ACTION_SEND_TASK, plan.remoteInput.action)
        assertEquals(DeviceIntents.AGENT_SERVICE_CLASS_NAME, plan.remoteInput.targetClassName)
        assertEquals(DeviceIntents.EXTRA_TEXT, plan.remoteInput.resultKey)
    }

    @Test
    fun channelsMatchContract() {
        val expected = listOf(
            NotificationChannelSpec("pico_idle", NotificationLevel.LOW),
            NotificationChannelSpec("pico_task", NotificationLevel.LOW),
            NotificationChannelSpec("pico_confirm", NotificationLevel.HIGH),
            NotificationChannelSpec("pico_error", NotificationLevel.DEFAULT),
        )
        assertEquals(expected, NotificationChannels.all)
        assertEquals(4, NotificationChannels.all.map { it.id }.distinct().size)
    }

    @Test
    fun notificationIdsMatchContract() {
        assertEquals(1001, NotificationIds.IDLE_OR_TASK)
        assertEquals(1002, NotificationIds.CONFIRM)
        assertEquals(1003, NotificationIds.ERROR)
    }

    @Test
    fun idleNeverStartsForeground() {
        val source = File(CONTROLLER_SOURCE).readText()
        assertFalse("待命通知不得启动前台服务", source.contains("startForeground"))
        assertFalse("V3-03 不涉及 FGS 类型", source.contains("foregroundServiceType"))
    }

    @Test
    fun pendingIntentsAreExplicitAndImmutable() {
        val source = File(CONTROLLER_SOURCE).readText()
        assertTrue("PendingIntent 必须显式组件", source.contains(".setClassName("))
        assertTrue("PendingIntent 必须 FLAG_IMMUTABLE", source.contains("FLAG_IMMUTABLE"))
        assertFalse("禁止可变 PendingIntent", source.contains("FLAG_MUTABLE"))
        var index = source.indexOf("PendingIntent.get")
        var count = 0
        while (index >= 0) {
            count++
            val window = source.substring(index, minOf(source.length, index + PENDING_INTENT_WINDOW))
            assertTrue("PendingIntent 必须使用不可变 flags：$window", window.contains("plan.remoteInput.flags"))
            index = source.indexOf("PendingIntent.get", index + 1)
        }
        assertEquals(2, count)
    }

    private companion object {
        const val HINT = "输入指令"
        const val CONTROLLER_SOURCE = "src/main/java/com/mini/pi/device/NotificationController.kt"
        const val PENDING_INTENT_WINDOW = 260
    }
}
