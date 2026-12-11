package com.mini.pi.device

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.mini.pi.MainActivity
import com.mini.pi.R

/**
 * 通知等级只在纯逻辑层出现，映射到平台常量集中在 Android 渲染处：
 * 单测断言契约等级（低/默认/高）时不加载 `NotificationManager`/`NotificationCompat`。
 */
enum class NotificationLevel { LOW, DEFAULT, HIGH }

data class NotificationChannelSpec(val id: String, val level: NotificationLevel)

object NotificationChannels {
    const val IDLE = "pico_idle"
    const val TASK = "pico_task"
    const val CONFIRM = "pico_confirm"
    const val ERROR = "pico_error"

    val all: List<NotificationChannelSpec> = listOf(
        NotificationChannelSpec(IDLE, NotificationLevel.LOW),
        NotificationChannelSpec(TASK, NotificationLevel.LOW),
        NotificationChannelSpec(CONFIRM, NotificationLevel.HIGH),
        NotificationChannelSpec(ERROR, NotificationLevel.DEFAULT),
    )
}

object NotificationIds {
    const val IDLE_OR_TASK = 1001
    const val CONFIRM = 1002
    const val ERROR = 1003
}

/**
 * RemoteInput 的纯组装结果：V3-04 的 AgentService 尚未实现，这里只冻结 action/组件/结果键/flags，
 * Android 侧再转换成显式 `Intent` + `RemoteInput` + `PendingIntent`（不实例化 Service）。
 */
data class RemoteInputSpec(
    val action: String,
    val targetClassName: String,
    val resultKey: String,
    val extras: Map<String, String>,
    val flags: Int,
)

object SendTaskIntent {
    fun compose(text: String, flags: Int): RemoteInputSpec = RemoteInputSpec(
        action = DeviceIntents.ACTION_SEND_TASK,
        targetClassName = DeviceIntents.AGENT_SERVICE_CLASS_NAME,
        resultKey = DeviceIntents.EXTRA_TEXT,
        extras = mapOf(DeviceIntents.EXTRA_TEXT to text),
        flags = flags,
    )
}

data class NotificationPlan(
    val channelId: String,
    val notificationId: Int,
    val ongoing: Boolean,
    val onlyAlertOnce: Boolean,
    val level: NotificationLevel,
    val remoteInput: RemoteInputSpec,
    val remoteInputHint: String,
) {
    companion object {
        /**
         * FR-N1 / DECISIONS D37：待命是低优先级普通 ongoing 通知，不启动 FGS。
         * API 33+ 未授予通知权限时返回 null，调用方不得发任务相关通知。
         */
        fun idle(hasPermission: Boolean, hint: String, pendingIntentFlags: Int): NotificationPlan? {
            if (!hasPermission) return null
            return NotificationPlan(
                channelId = NotificationChannels.IDLE,
                notificationId = NotificationIds.IDLE_OR_TASK,
                ongoing = true,
                onlyAlertOnce = true,
                level = NotificationLevel.LOW,
                remoteInput = SendTaskIntent.compose(text = "", flags = pendingIntentFlags),
                remoteInputHint = hint,
            )
        }
    }
}

class NotificationController(context: Context) {
    private val appContext = context.applicationContext

    /**
     * 返回 null 表示权限门禁拦下了通知（API 33+ 未授予 POST_NOTIFICATIONS），
     * 调用方据此不得把待命态当作任务可启动信号（DECISIONS D37）。
     */
    fun showIdle(): NotificationPlan? {
        val plan = NotificationPlan.idle(
            hasPermission = hasNotificationPermission(appContext),
            hint = appContext.getString(R.string.pico_notification_input_hint),
            pendingIntentFlags = PENDING_INTENT_FLAGS,
        ) ?: return null
        ensureChannels()
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return null
        manager.notify(plan.notificationId, buildIdle(plan))
        return plan
    }

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        NotificationChannels.all.forEach { spec ->
            if (manager.getNotificationChannel(spec.id) == null) {
                manager.createNotificationChannel(buildChannel(spec))
            }
        }
    }

    private fun buildChannel(spec: NotificationChannelSpec): NotificationChannel =
        NotificationChannel(spec.id, channelName(spec.id), spec.level.importance()).apply {
            if (spec.level == NotificationLevel.LOW) {
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
        }

    private fun buildIdle(plan: NotificationPlan): Notification {
        val remoteInput = RemoteInput.Builder(plan.remoteInput.resultKey)
            .setLabel(plan.remoteInputHint)
            .build()
        val sendIntent = Intent(plan.remoteInput.action)
            .setClassName(appContext, plan.remoteInput.targetClassName)
        val sendPendingIntent = PendingIntent.getService(
            appContext,
            REQUEST_SEND_TASK,
            sendIntent,
            plan.remoteInput.flags,
        )
        val sendAction = NotificationCompat.Action.Builder(
            R.drawable.ic_pico_device,
            appContext.getString(R.string.pico_notification_send),
            sendPendingIntent,
        ).addRemoteInput(remoteInput).build()

        val openPendingIntent = PendingIntent.getActivity(
            appContext,
            REQUEST_OPEN_APP,
            Intent(appContext, MainActivity::class.java).setAction(DeviceIntents.ACTION_OPEN_APP),
            plan.remoteInput.flags,
        )
        val openAction = NotificationCompat.Action.Builder(
            R.drawable.ic_pico_device,
            appContext.getString(R.string.pico_notification_open),
            openPendingIntent,
        ).build()

        return NotificationCompat.Builder(appContext, plan.channelId)
            .setSmallIcon(R.drawable.ic_pico_device)
            .setContentTitle(appContext.getString(R.string.pico_notification_idle_title))
            .setContentText(appContext.getString(R.string.pico_notification_idle_text))
            .setContentIntent(openPendingIntent)
            .setOngoing(plan.ongoing)
            .setOnlyAlertOnce(plan.onlyAlertOnce)
            .setPriority(plan.level.priority())
            .setSilent(true)
            .addAction(sendAction)
            .addAction(openAction)
            .build()
    }

    private fun channelName(id: String): String = when (id) {
        NotificationChannels.IDLE -> appContext.getString(R.string.pico_channel_idle)
        NotificationChannels.TASK -> appContext.getString(R.string.pico_channel_task)
        NotificationChannels.CONFIRM -> appContext.getString(R.string.pico_channel_confirm)
        NotificationChannels.ERROR -> appContext.getString(R.string.pico_channel_error)
        else -> id
    }

    private companion object {
        const val REQUEST_SEND_TASK = 1
        const val REQUEST_OPEN_APP = 2
    }
}

/** API 33 起才有 POST_NOTIFICATIONS；低版本通知权限隐含在“通知开关”里，视为已授予。 */
fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
}

internal val PENDING_INTENT_FLAGS: Int =
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

private fun NotificationLevel.importance(): Int = when (this) {
    NotificationLevel.LOW -> NotificationManager.IMPORTANCE_LOW
    NotificationLevel.DEFAULT -> NotificationManager.IMPORTANCE_DEFAULT
    NotificationLevel.HIGH -> NotificationManager.IMPORTANCE_HIGH
}

private fun NotificationLevel.priority(): Int = when (this) {
    NotificationLevel.LOW -> NotificationCompat.PRIORITY_LOW
    NotificationLevel.DEFAULT -> NotificationCompat.PRIORITY_DEFAULT
    NotificationLevel.HIGH -> NotificationCompat.PRIORITY_HIGH
}
