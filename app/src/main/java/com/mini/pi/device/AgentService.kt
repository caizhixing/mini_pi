package com.mini.pi.device

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.mini.pi.MainActivity
import com.mini.pi.MiniPiApplication
import com.mini.pi.R
import com.mini.pi.core.SystemClock
import com.mini.pi.shared.device.CapabilityState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * FR-N2/N3/N5：只在任务期存在的前台 Service。通知栏 RemoteInput 直接以显式组件启动，
 * 任务结束/异常/停止后立即退出 FGS 并回待命通知；`START_NOT_STICKY` 保证进程被杀后不自动续跑。
 */
class AgentService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var notificationController: NotificationController
    private lateinit var outcomeStore: TaskOutcomeStore
    private var controller: AgentServiceController? = null
    private var budgetJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        notificationController = NotificationController(this).also { it.ensureChannels() }
        outcomeStore = TaskOutcomeStore(File(filesDir, OUTCOME_FILE))
        val container = (application as? MiniPiApplication)?.container
        if (container == null) {
            stopSelf()
            return
        }
        val active = AgentServiceController(
            engine = container.engine,
            budget = TaskBudget(),
            clock = SystemClock,
            gate = { TaskStartGate.evaluate(notificationsAllowed()) },
            callbacks = callbacks(),
            scope = serviceScope,
        )
        controller = active
        active.start()
        active.onServiceCreated()
        budgetJob = serviceScope.launch {
            while (isActive) {
                delay(BUDGET_TICK_MS)
                active.onBudgetTick()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val active = controller
        if (active == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        when (intent?.action) {
            DeviceIntents.ACTION_SEND_TASK -> active.sendTask(readTaskText(intent))
            DeviceIntents.ACTION_STOP_TASK -> active.stopTask()
            else -> {
                active.onServiceCreated()
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        budgetJob?.cancel()
        controller?.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun notificationsAllowed(): Boolean =
        hasNotificationPermission(this) && NotificationManagerCompat.from(this).areNotificationsEnabled()

    private fun callbacks(): AgentServiceCallbacks = object : AgentServiceCallbacks {
        override fun startForeground() = promoteToForeground()

        override fun stopForeground() = stopForeground(Service.STOP_FOREGROUND_REMOVE)

        override fun showIdleNotification() {
            notificationController.showIdle()
        }

        override fun saveOutcome(outcome: TaskOutcome) = outcomeStore.save(outcome)

        override fun onBlankInputIgnored() {
            Log.w(TAG, "丢弃空任务文本")
        }

        override fun onTaskStartBlocked(state: CapabilityState) {
            Log.w(TAG, "拒绝启动任务：${state.capability} ${state.detail}")
        }

        override fun onError(message: String) = postError(message)

        override fun stopService() {
            stopSelf()
        }
    }

    private fun readTaskText(intent: Intent): String {
        val remote = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(DeviceIntents.EXTRA_TEXT)
            ?.toString()
        return remote ?: intent.getStringExtra(DeviceIntents.EXTRA_TEXT).orEmpty()
    }

    private fun promoteToForeground() {
        val notification = buildTaskNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationIds.IDLE_OR_TASK,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NotificationIds.IDLE_OR_TASK, notification)
        }
    }

    private fun buildTaskNotification(): Notification {
        val open = openAppPendingIntent(SERVICE_REQUEST_OPEN)
        val stop = PendingIntent.getService(
            this,
            SERVICE_REQUEST_STOP,
            Intent(this, AgentService::class.java).setAction(DeviceIntents.ACTION_STOP_TASK),
            SERVICE_INTENT_FLAGS,
        )
        return NotificationCompat.Builder(this, NotificationChannels.TASK)
            .setSmallIcon(R.drawable.ic_pico_device)
            .setContentTitle(getString(R.string.pico_channel_task))
            .setContentText(getString(R.string.pico_tile_running))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .addAction(R.drawable.ic_pico_device, getString(android.R.string.cancel), stop)
            .build()
    }

    private fun postError(message: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notification = NotificationCompat.Builder(this, NotificationChannels.ERROR)
            .setSmallIcon(R.drawable.ic_pico_device)
            .setContentTitle(getString(R.string.pico_channel_error))
            .setContentText(message)
            .setContentIntent(openAppPendingIntent(SERVICE_REQUEST_ERROR_OPEN))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        manager.notify(NotificationIds.ERROR, notification)
    }

    private fun openAppPendingIntent(requestCode: Int): PendingIntent = PendingIntent.getActivity(
        this,
        requestCode,
        Intent(this, MainActivity::class.java).setAction(DeviceIntents.ACTION_OPEN_APP),
        SERVICE_INTENT_FLAGS,
    )

    private companion object {
        const val TAG = "AgentService"
        const val OUTCOME_FILE = "task_outcome.tsv"
        const val BUDGET_TICK_MS = 1_000L
        const val SERVICE_REQUEST_OPEN = 10
        const val SERVICE_REQUEST_STOP = 11
        const val SERVICE_REQUEST_ERROR_OPEN = 12
        const val SERVICE_INTENT_FLAGS =
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}

