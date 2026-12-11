package com.mini.pi.device

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TileStateTest {
    @Test
    fun clickByState() {
        assertEquals(TileAction.OpenApp, TileState.clickByState(running = false))

        val action = TileState.clickByState(running = true)
        assertTrue(action is TileAction.StopTask)
        if (action is TileAction.StopTask) {
            assertEquals(DeviceIntents.ACTION_STOP_TASK, action.action)
            assertEquals(DeviceIntents.AGENT_SERVICE_CLASS_NAME, action.targetClassName)
        }
    }

    @Test
    fun tileServiceDispatchesByState() {
        val source = File(TILE_SOURCE).readText()
        assertTrue(
            "tile 点击必须按运行态分派",
            source.contains("TileState.clickByState(TileRuntime.running.value)"),
        )
        assertTrue(source.contains("TileAction.OpenApp -> openApp()"))
        assertTrue(source.contains("is TileAction.StopTask -> stopTask(action)"))
        assertFalse("D42：tile 常驻但不自动添加", source.contains("requestListeningState"))
    }

    @Test
    fun setRunningDrivesClickState() {
        TileRuntime.setRunning(true)
        assertTrue(TileRuntime.running.value)
        val action = TileState.clickByState(TileRuntime.running.value)
        assertTrue(action is TileAction.StopTask)
        TileRuntime.setRunning(false)
        assertFalse(TileRuntime.running.value)
    }

    @Test
    fun manifestDeclaresTile() {
        val manifest = File(MANIFEST).readText()
        val start = manifest.indexOf(".device.PicoTileService")
        assertTrue("Manifest 未声明 PicoTileService", start >= 0)
        val block = manifest.substring(start, minOf(manifest.length, start + BLOCK_WINDOW))
        assertTrue(block.contains("android:exported=\"true\""))
        assertTrue(block.contains("android:icon=\"@drawable/ic_pico_device\""))
        assertTrue(block.contains("android:label=\"@string/pico_tile_label\""))
        assertTrue(block.contains("android:permission=\"android.permission.BIND_QUICK_SETTINGS_TILE\""))
        assertTrue(block.contains("android.service.quicksettings.action.QS_TILE"))
    }

    private companion object {
        const val TILE_SOURCE = "src/main/java/com/mini/pi/device/TileService.kt"
        const val MANIFEST = "src/main/AndroidManifest.xml"
        const val BLOCK_WINDOW = 420
    }
}
