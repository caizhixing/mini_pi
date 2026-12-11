package com.mini.pi.device

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.AgentState
import com.mini.pi.core.Clock
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.SessionSummary
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.ChatEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

internal class FakeClock(var nowMillis: Long = 1_000L) : Clock {
    override fun nowMillis(): Long = nowMillis

    override fun nowIso(): String = "2026-01-01T00:00:00Z"
}

internal class RecordingCallbacks : AgentServiceCallbacks {
    var foregroundStarts = 0
    var foregroundStops = 0
    var idleCount = 0
    var blankIgnoredCount = 0
    var taskBlockedCount = 0
    var stopServiceCount = 0
    val blockedStates = mutableListOf<CapabilityState>()
    val outcomes = mutableListOf<TaskOutcome>()
    val errors = mutableListOf<String>()

    override fun startForeground() {
        foregroundStarts += 1
    }

    override fun stopForeground() {
        foregroundStops += 1
    }

    override fun showIdleNotification() {
        idleCount += 1
    }

    override fun saveOutcome(outcome: TaskOutcome) {
        outcomes += outcome
    }

    override fun onBlankInputIgnored() {
        blankIgnoredCount += 1
    }

    override fun onTaskStartBlocked(state: CapabilityState) {
        taskBlockedCount += 1
        blockedStates += state
    }

    override fun onError(message: String) {
        errors += message
    }

    override fun stopService() {
        stopServiceCount += 1
    }
}

internal class FakeChatEngine(
    private val initializeResult: Boolean = true,
    sessionId: String = "",
) : ChatEngine {
    val calls = mutableListOf<String>()
    val texts = mutableListOf<String>()
    var sendFailure: Exception? = null
    var initializeGate: CompletableDeferred<Unit>? = null
    var newSessionGate: CompletableDeferred<Unit>? = null
    private val eventsFlow = MutableSharedFlow<AgentEvent>()
    private val stateFlow = MutableStateFlow(AgentState(sessionId = sessionId))
    private val confirmationsFlow = MutableSharedFlow<ConfirmationRequest>()
    private val settingsFlow = MutableStateFlow(AppSettings(apiKey = "test-key"))
    private val sessionsFlow = MutableStateFlow(emptyList<SessionSummary>())

    override val state: StateFlow<AgentState> = stateFlow.asStateFlow()
    override val events: SharedFlow<AgentEvent> = eventsFlow.asSharedFlow()
    override val confirmations: SharedFlow<ConfirmationRequest> = confirmationsFlow.asSharedFlow()
    override val settings: StateFlow<AppSettings> = settingsFlow.asStateFlow()
    override val sessions: StateFlow<List<SessionSummary>> = sessionsFlow.asStateFlow()

    override suspend fun initialize(): Boolean {
        calls += "initialize"
        initializeGate?.await()
        return initializeResult
    }

    override fun send(text: String) {
        calls += "send"
        texts += text
        sendFailure?.let { throw it }
    }

    override fun steer(text: String) {
        calls += "steer"
        texts += text
    }

    override fun abort() {
        calls += "abort"
    }

    override suspend fun newSession() {
        calls += "newSession"
        newSessionGate?.await()
    }

    override suspend fun openSession(sessionId: String) {
        calls += "openSession"
    }

    override suspend fun refreshSessions() {
        calls += "refreshSessions"
    }

    override suspend fun compact(focus: String?): Boolean {
        calls += "compact"
        return true
    }

    override suspend fun updateSettings(newSettings: AppSettings) {
        calls += "updateSettings"
    }

    override fun resolveConfirmation(requestId: String, decision: ConfirmationDecision) {
        calls += "resolveConfirmation"
    }

    override fun close() {
        calls += "close"
    }

    suspend fun emit(event: AgentEvent) {
        eventsFlow.emit(event)
    }
}

internal fun newController(
    engine: FakeChatEngine,
    callbacks: RecordingCallbacks,
    scope: kotlinx.coroutines.CoroutineScope,
    budget: TaskBudget = TaskBudget(),
    clock: FakeClock = FakeClock(),
    gate: () -> TaskStartDecision = { TaskStartDecision.Allowed },
): AgentServiceController = AgentServiceController(
    engine = engine,
    budget = budget,
    clock = clock,
    gate = gate,
    callbacks = callbacks,
    scope = scope,
)
