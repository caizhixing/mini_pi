package com.mini.pi.device

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * FR-N7 / DECISIONS D37：重启或本包升级后只重发待命普通通知，绝不 startForeground、
 * 不启动 Service——用户没发起任务时进程不得被 FGS 常驻。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        when (BootAction.noFgsOnBoot(hasNotificationPermission(context))) {
            BootAction.RepublishIdle -> NotificationController(context).showIdle()
            BootAction.Ignore -> Unit
        }
    }
}

sealed interface BootAction {
    data object RepublishIdle : BootAction
    data object Ignore : BootAction

    companion object {
        fun noFgsOnBoot(hasNotificationPermission: Boolean): BootAction =
            if (hasNotificationPermission) RepublishIdle else Ignore
    }
}
