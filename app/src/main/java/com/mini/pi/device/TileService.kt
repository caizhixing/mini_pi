package com.mini.pi.device

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.mini.pi.MainActivity
import com.mini.pi.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface TileAction {
    data object OpenApp : TileAction
    data class StopTask(val action: String, val targetClassName: String) : TileAction
}

/** FR-N6 / DECISIONS D42：待命点 tile 打开 App，执行中点 tile 发 ACTION_STOP_TASK。 */
object TileState {
    fun clickByState(running: Boolean): TileAction =
        if (running) {
            TileAction.StopTask(
                action = DeviceIntents.ACTION_STOP_TASK,
                targetClassName = DeviceIntents.AGENT_SERVICE_CLASS_NAME,
            )
        } else {
            TileAction.OpenApp
        }
}

/**
 * V3-04 交接点：AgentService 在任务开始/结束时调用 [setRunning]；tile 与 Service 同进程，
 * 进程重建时从待命起步，读写同一对象避免状态分叉。
 */
object TileRuntime {
    private val mutableRunning = MutableStateFlow(false)
    val running: StateFlow<Boolean> = mutableRunning.asStateFlow()

    fun setRunning(value: Boolean) {
        mutableRunning.value = value
    }
}

class PicoTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        renderTile()
    }

    override fun onClick() {
        super.onClick()
        when (val action = TileState.clickByState(TileRuntime.running.value)) {
            TileAction.OpenApp -> openApp()
            is TileAction.StopTask -> stopTask(action)
        }
        renderTile()
    }

    private fun renderTile() {
        val tile = qsTile ?: return
        val running = TileRuntime.running.value
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(if (running) R.string.pico_tile_running else R.string.pico_tile_idle)
        tile.updateTile()
    }

    @Suppress("DEPRECATION")
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).setAction(DeviceIntents.ACTION_OPEN_APP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, REQUEST_OPEN_APP, intent, PENDING_INTENT_FLAGS),
            )
        } else {
            startActivityAndCollapse(intent)
        }
    }

    private fun stopTask(action: TileAction.StopTask) {
        val intent = Intent(action.action).setClassName(packageName, action.targetClassName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private companion object {
        const val REQUEST_OPEN_APP = 3
    }
}
