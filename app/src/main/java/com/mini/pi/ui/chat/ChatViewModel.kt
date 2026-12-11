package com.mini.pi.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mini.pi.core.AgentEvent
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.ChatEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class LocalUiState(
    val initialized: Boolean = false,
    val input: String = "",
    val error: ChatError? = null,
    val liveTools: List<ToolExecutionUi> = emptyList(),
)

/**
 * 只依赖 ChatEngine 门面；旋转时 ViewModel 存活，订阅与进行中的本轮都不重建。
 * 进程级引擎的生命周期由 AppContainer 拥有，这里不调用 close()。
 */
class ChatViewModel(private val engine: ChatEngine) : ViewModel() {
    private val local = MutableStateFlow(LocalUiState())
    private val confirmations = MutableStateFlow<List<ConfirmationRequest>>(emptyList())

    val uiState: StateFlow<ChatUiState> = combine(
        engine.state,
        engine.settings,
        engine.sessions,
        local,
        confirmations,
    ) { agent, settings, sessions, localState, pendingConfirmations ->
        ChatUiState(
            initialized = localState.initialized,
            isConfigured = settings.isConfigured,
            messages = agent.messages,
            streamingMessage = agent.streamingMessage,
            isStreaming = agent.isStreaming,
            pendingToolCalls = agent.pendingToolCalls,
            liveTools = localState.liveTools,
            input = localState.input,
            error = localState.error ?: agent.errorMessage?.let { ChatError(null, it) },
            confirmations = pendingConfirmations,
            sessions = sessions,
            settings = settings,
            contextTokens = agent.contextTokens,
            totalCostUsd = agent.totalCostUsd,
            turnCount = agent.turnCount,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ChatUiState())

    init {
        viewModelScope.launch { engine.events.collect(::onAgentEvent) }
        viewModelScope.launch {
            engine.confirmations.collect { request -> confirmations.update { it + request } }
        }
        viewModelScope.launch {
            // 引擎由 AppContainer 进程级持有：会话已存在时再 initialize() 会 replaceAgent → abort 进行中的本轮
            //（Back 结束 Activity 后重进 App 的场景），因此只在引擎尚未启动会话时初始化。
            if (engine.state.value.sessionId.isBlank()) {
                engine.initialize()
            }
            local.update { it.copy(initialized = true) }
            engine.refreshSessions()
        }
    }

    fun onInputChange(text: String) {
        local.update { it.copy(input = text) }
    }

    fun send() {
        val state = uiState.value
        if (!state.canSend) return
        val text = state.input.trim()
        local.update { it.copy(input = "", error = null, liveTools = emptyList()) }
        engine.send(text)
    }

    fun abort() {
        local.update { it.copy(liveTools = emptyList()) }
        engine.abort()
    }

    fun newSession() {
        local.update { it.copy(error = null, liveTools = emptyList()) }
        viewModelScope.launch {
            engine.newSession()
            engine.refreshSessions()
        }
    }

    fun openSession(sessionId: String) {
        local.update { it.copy(error = null, liveTools = emptyList()) }
        viewModelScope.launch {
            engine.openSession(sessionId)
            engine.refreshSessions()
        }
    }

    fun loadSessions() {
        viewModelScope.launch { engine.refreshSessions() }
    }

    fun resolveConfirmation(decision: ConfirmationDecision) {
        val request = confirmations.value.firstOrNull() ?: return
        confirmations.update { it.drop(1) }
        engine.resolveConfirmation(request.id, decision)
    }

    fun saveSettings(settings: AppSettings, onSaved: () -> Unit) {
        viewModelScope.launch {
            engine.updateSettings(settings)
            local.update { it.copy(error = null) }
            onSaved()
        }
    }

    private fun onAgentEvent(event: AgentEvent) {
        when (event) {
            is AgentEvent.Failure -> local.update { it.copy(error = ChatError(event.category, event.message)) }
            is AgentEvent.ToolExecutionStart -> local.update { state ->
                state.copy(
                    liveTools = state.liveTools.filterNot { it.toolCallId == event.toolCallId } +
                        ToolExecutionUi(event.toolCallId, event.toolName, event.argumentsJson),
                )
            }
            is AgentEvent.ToolExecutionEnd -> local.update { state ->
                state.copy(
                    liveTools = state.liveTools.map { tool ->
                        if (tool.toolCallId == event.toolCallId) {
                            tool.copy(isPending = false, output = event.result.content, isError = event.result.isError)
                        } else {
                            tool
                        }
                    },
                )
            }
            is AgentEvent.AgentEnd -> refreshSessions()
            else -> Unit
        }
    }

    private fun refreshSessions() {
        viewModelScope.launch { engine.refreshSessions() }
    }

    companion object {
        fun factory(engine: ChatEngine): ViewModelProvider.Factory = viewModelFactory {
            initializer { ChatViewModel(engine) }
        }
    }
}
