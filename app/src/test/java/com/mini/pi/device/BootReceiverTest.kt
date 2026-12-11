package com.mini.pi.device

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BootReceiverTest {
    @Test
    fun noFgsOnBoot() {
        assertEquals(BootAction.RepublishIdle, BootAction.noFgsOnBoot(hasNotificationPermission = true))
        assertEquals(BootAction.Ignore, BootAction.noFgsOnBoot(hasNotificationPermission = false))
    }

    @Test
    fun receiverOnlyRepublishesIdleNotification() {
        val source = File(RECEIVER_SOURCE).readText()
        assertTrue(source.contains("Intent.ACTION_BOOT_COMPLETED"))
        assertTrue(source.contains("NotificationController(context).showIdle()"))
        assertFalse("开机不得启动前台服务", source.contains("startForeground("))
        assertFalse("开机不得启动 Service", source.contains("startService("))
        assertFalse("开机不得启动前台 Service", source.contains("startForegroundService("))
    }

    @Test
    fun manifestDeclaresReceiver() {
        val manifest = File(MANIFEST).readText()
        assertTrue(manifest.contains("android.permission.RECEIVE_BOOT_COMPLETED"))
        val start = manifest.indexOf(".device.BootReceiver")
        assertTrue("Manifest 未声明 BootReceiver", start >= 0)
        val block = manifest.substring(start, minOf(manifest.length, start + BLOCK_WINDOW))
        assertTrue(block.contains("android:exported=\"false\""))
        assertTrue(block.contains("android.intent.action.BOOT_COMPLETED"))
        assertTrue(block.contains("android.intent.action.MY_PACKAGE_REPLACED"))
    }

    private companion object {
        const val RECEIVER_SOURCE = "src/main/java/com/mini/pi/device/BootReceiver.kt"
        const val MANIFEST = "src/main/AndroidManifest.xml"
        const val BLOCK_WINDOW = 320
    }
}
