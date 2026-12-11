package com.mini.pi.shared.domain

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.AgentState
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.SessionSummary
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface ChatEngine {
    val state: StateFlow<AgentState>
    val events: SharedFlow<AgentEvent>
    val confirmations: SharedFlow<ConfirmationRequest>
    val settings: StateFlow<AppSettings>
    val sessions: StateFlow<List<SessionSummary>>

    suspend fun initialize(): Boolean

    fun send(text: String)

    fun steer(text: String)

    fun abort()

    suspend fun newSession()

    suspend fun openSession(sessionId: String)

    suspend fun refreshSessions()

    suspend fun compact(focus: String?): Boolean

    suspend fun updateSettings(newSettings: AppSettings)

    fun resolveConfirmation(requestId: String, decision: ConfirmationDecision)

    fun close()

    /**
     * 当前工具集（只读）。工具在 [initialize]/[send] 时才装配，UI 与测试据此核对装配结果。
     */
    fun toolNames(): List<String>
}
