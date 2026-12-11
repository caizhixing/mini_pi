package com.mini.pi.device

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.Clock
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.MessageRole
import com.mini.pi.core.StopReason
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.domain.ChatEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

interface AgentServiceCallbacks {
    fun onTaskStartBlocked(state: CapabilityState)

    fun startForeground()

    fun stopForeground()

    fun showIdleNotification()

    fun saveOutcome(outcome: TaskOutcome)

    fun onBlankInputIgnored()

    fun onError(message: String)

    fun stopService()
}

/**
 * FR-N2/N3/N5 的纯状态机：Service 只负责 Android 生命周期，任务相位、预算、结果与
 * FGS/待命通知的切换都在这里，便于 JVM 单测。`TileRuntime` 是纯 JVM 单例，直接接线，
 * 保证通知栏停止与 QS tile 看到同一运行态。
 */
class AgentServiceController(
    private val engine: ChatEngine,
    private val budget: TaskBudget,
    private val clock: Clock,
    private val gate: () -> TaskStartDecision,
    private val callbacks: AgentServiceCallbacks,
    private val scope: CoroutineScope,
) {
    private enum class Phase { IDLE, RUNNING }

    private var phase = Phase.IDLE
    private var stopRequested = false
    private var generation = 0
    private var eventsJob: Job? = null

    fun start() {
        if (eventsJob != null) return
        eventsJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            engine.events.collect { event -> onAgentEvent(event) }
        }
    }

    fun onServiceCreated() {
        TileRuntime.setRunning(false)
        callbacks.showIdleNotification()
    }

    fun sendTask(text: String) {
        val command = text.trim()
        if (command.isEmpty()) {
            callbacks.onBlankInputIgnored()
            if (phase == Phase.IDLE) callbacks.stopService()
            return
        }
        when (phase) {
            Phase.IDLE -> when (val decision = gate()) {
                TaskStartDecision.Allowed -> beginTask(command)
                is TaskStartDecision.Needs -> {
                    callbacks.onTaskStartBlocked(decision.state)
                    callbacks.showIdleNotification()
                    callbacks.stopService()
                }
            }
            Phase.RUNNING -> engine.steer(command)
        }
    }

    fun stopTask() {
        if (phase == Phase.IDLE) {
            TileRuntime.setRunning(false)
            callbacks.showIdleNotification()
            callbacks.stopService()
            return
        }
        stopRequested = true
        engine.abort()
        finish(TaskOutcomeKind.CANCELLED, CANCELLED_SUMMARY)
    }

    fun onBudgetTick() {
        if (phase != Phase.RUNNING) return
        budget.onTick(clock.nowMillis())?.let(::onBudgetTrip)
    }

    fun close() {
        eventsJob?.cancel()
        eventsJob = null
        generation += 1
        budget.stop()
        if (phase == Phase.RUNNING) {
            phase = Phase.IDLE
            engine.abort()
            TileRuntime.setRunning(false)
            callbacks.stopForeground()
        }
    }

    private fun beginTask(command: String) {
        phase = Phase.RUNNING
        stopRequested = false
        generation += 1
        val taskGeneration = generation
        budget.start(clock.nowMillis())
        callbacks.startForeground()
        TileRuntime.setRunning(true)
        scope.launch {
            try {
                if (engine.state.value.sessionId.isBlank() && !engine.initialize()) {
                    fail(UNCONFIGURED_SUMMARY)
                    return@launch
                }
                if (taskGeneration != generation) return@launch
                engine.newSession()
                if (taskGeneration != generation) return@launch
                engine.send(command)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                if (taskGeneration == generation) fail("任务启动失败：${failure.message ?: "未知错误"}")
            }
        }
    }

    private fun onAgentEvent(event: AgentEvent) {
        if (phase != Phase.RUNNING) return
        when (event) {
            is AgentEvent.TurnStart -> budget.onStep(clock.nowMillis())?.let(::onBudgetTrip)
            is AgentEvent.AgentEnd -> if (!stopRequested) finishAgentEnd(event.messages)
            is AgentEvent.Failure -> if (!stopRequested && event.category != ErrorCategory.SESSION) {
                finish(TaskOutcomeKind.FAILURE, summarize(event.message, FAILURE_SUMMARY))
            }
            else -> Unit
        }
    }

    private fun onBudgetTrip(trip: TaskBudgetTrip) {
        if (phase != Phase.RUNNING) return
        engine.abort()
        val summary = when (trip.limit) {
            TaskBudgetLimit.STEPS -> STEPS_LIMIT_SUMMARY
            TaskBudgetLimit.DURATION -> DURATION_LIMIT_SUMMARY
        }
        val kind = if (trip.limit == TaskBudgetLimit.DURATION) {
            TaskOutcomeKind.TIMEOUT
        } else {
            TaskOutcomeKind.FAILURE
        }
        finish(kind, summary)
    }

    private fun finishAgentEnd(messages: List<ChatMessage>) {
        val lastAssistant = messages.lastOrNull { it.role == MessageRole.ASSISTANT }
        if (lastAssistant?.stopReason == StopReason.ERROR) {
            finish(TaskOutcomeKind.FAILURE, summarize(lastAssistant.content, FAILURE_SUMMARY))
            return
        }
        val content = messages
            .lastOrNull { it.role == MessageRole.ASSISTANT && it.content.isNotBlank() }
            ?.content
        finish(TaskOutcomeKind.SUCCESS, summarize(content.orEmpty(), SUCCESS_SUMMARY))
    }

    private fun fail(message: String) {
        finish(TaskOutcomeKind.FAILURE, message)
    }

    private fun finish(kind: TaskOutcomeKind, summary: String) {
        if (phase == Phase.IDLE) return
        phase = Phase.IDLE
        generation += 1
        budget.stop()
        TileRuntime.setRunning(false)
        callbacks.stopForeground()
        callbacks.showIdleNotification()
        callbacks.saveOutcome(
            TaskOutcome(kind = kind, summary = summary, finishedAtMillis = clock.nowMillis()),
        )
        if (kind == TaskOutcomeKind.FAILURE || kind == TaskOutcomeKind.TIMEOUT) {
            callbacks.onError(summary)
        }
        callbacks.stopService()
    }

    private fun summarize(text: String, fallback: String): String {
        val singleLine = text.replace('\n', ' ').replace('\r', ' ').trim()
        if (singleLine.isEmpty()) return fallback
        return singleLine.take(MAX_SUMMARY_CHARS)
    }

    private companion object {
        const val MAX_SUMMARY_CHARS = 160
        const val SUCCESS_SUMMARY = "任务完成"
        const val FAILURE_SUMMARY = "任务失败"
        const val CANCELLED_SUMMARY = "任务已停止"
        const val UNCONFIGURED_SUMMARY = "任务未启动：请先在设置中填写 API Key"
        const val STEPS_LIMIT_SUMMARY = "任务步数超过上限，已停止"
        const val DURATION_LIMIT_SUMMARY = "任务时长超过上限，已停止"
    }
}
