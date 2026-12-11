package com.mini.pi.ui

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.AgentState
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.SessionSummary
import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.ChatEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeChatEngine(
    initialSettings: AppSettings = AppSettings(apiKey = "test-key"),
    initialState: AgentState = AgentState(sessionId = "session-1"),
) : ChatEngine {
    override val state = MutableStateFlow(initialState)
    override val events = MutableSharedFlow<AgentEvent>(extraBufferCapacity = 64)
    override val confirmations = MutableSharedFlow<ConfirmationRequest>(extraBufferCapacity = 16)
    override val settings = MutableStateFlow(initialSettings)
    override val sessions = MutableStateFlow<List<SessionSummary>>(emptyList())

    val sent = mutableListOf<String>()
    val steered = mutableListOf<String>()
    val openedSessions = mutableListOf<String>()
    val resolved = mutableListOf<Pair<String, ConfirmationDecision>>()
    val updatedSettings = mutableListOf<AppSettings>()
    var initializeCalls = 0
    var newSessionCalls = 0
    var abortCalls = 0
    var refreshCalls = 0
    var compactCalls = 0

    override suspend fun initialize(): Boolean {
        initializeCalls++
        return true
    }

    fun applyState(next: AgentState) {
        state.value = next
    }

    override fun send(text: String) {
        sent += text
    }

    override fun steer(text: String) {
        steered += text
    }

    override fun abort() {
        abortCalls++
    }

    override suspend fun newSession() {
        newSessionCalls++
    }

    override suspend fun openSession(sessionId: String) {
        openedSessions += sessionId
    }

    override suspend fun refreshSessions() {
        refreshCalls++
    }

    override suspend fun compact(focus: String?): Boolean {
        compactCalls++
        return true
    }

    override suspend fun updateSettings(newSettings: AppSettings) {
        updatedSettings += newSettings
        settings.value = newSettings
    }

    override fun resolveConfirmation(requestId: String, decision: ConfirmationDecision) {
        resolved += requestId to decision
    }

    override fun close() = Unit

    override fun toolNames(): List<String> = emptyList()
}
