package com.mini.pi.shared.domain.impl

import com.mini.pi.core.Agent
import com.mini.pi.core.AgentConfig
import com.mini.pi.core.AgentEvent
import com.mini.pi.core.AgentInitialState
import com.mini.pi.core.AgentState
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.Clock
import com.mini.pi.core.Compactor
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.EnvironmentInfo
import com.mini.pi.core.LlmProvider
import com.mini.pi.core.PromptBuilder
import com.mini.pi.core.SessionStore
import com.mini.pi.core.SessionSummary
import com.mini.pi.core.Shell
import com.mini.pi.core.TokenEstimator
import com.mini.pi.core.Workspace
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.ChatEngine
import com.mini.pi.shared.domain.SettingsStore
import com.mini.pi.shared.domain.ToolGateProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class ChatEngineImpl(
    private val settingsStore: SettingsStore,
    private val workspace: Workspace,
    private val shell: Shell,
    private val providerFactory: (AppSettings) -> LlmProvider,
    private val compactorFactory: (LlmProvider, AppSettings) -> Compactor,
    private val promptBuilderFactory: (EnvironmentInfo) -> PromptBuilder,
    sessionsDir: File,
    private val clock: Clock,
    parentScope: CoroutineScope,
    private val osName: String = System.getProperty("os.name") ?: "Android",
    private val toolFactory: ((ToolGateProvider) -> List<AgentTool>)? = null,
) : ChatEngine {
    private val engineScope = CoroutineScope(parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]))
    private val sessionRepository = SessionRepository(sessionsDir, workspace.rootPath, clock)
    private val broker = ConfirmationBroker(readOnly = { currentSettings().readOnlyMode })
    private val _state = MutableStateFlow(AgentState())
    private val _events = MutableSharedFlow<AgentEvent>(extraBufferCapacity = 256)
    private val _sessions = MutableStateFlow<List<SessionSummary>>(emptyList())
    private var currentSession: SessionStore? = null
    private var activeAgent: Agent? = null
    private var appliedSettings: AppSettings? = null
    private var collectors: List<Job> = emptyList()
    private var trackedStreaming: ChatMessage? = null
    private val trackedPending = mutableSetOf<String>()
    private var trackedCostUsd = 0.0
    private var assembledTools: List<AgentTool> = emptyList()
    private var closed = false

    override val state: StateFlow<AgentState> = _state.asStateFlow()
    override val events: SharedFlow<AgentEvent> = _events.asSharedFlow()
    override val confirmations: SharedFlow<ConfirmationRequest> = broker.requests
    override val settings: StateFlow<AppSettings> = settingsStore.settings
    override val sessions: StateFlow<List<SessionSummary>> = _sessions.asStateFlow()

    override suspend fun initialize(): Boolean {
        settingsStore.load()
        refreshSessions()
        val settings = currentSettings()
        if (!settings.isConfigured) {
            replaceAgent(null)
            currentSession = null
            resetTracking()
            _state.value = AgentState()
            return false
        }
        val session = sessionRepository.latest() ?: sessionRepository.create(settings.model)
        currentSession = session
        val agent = buildAgent(settings, session, sessionRepository.messages(session))
        resetTracking()
        replaceAgent(agent)
        _state.value = merge(agent.state.value)
        refreshSessions()
        return true
    }

    override fun send(text: String) {
        if (closed) return
        engineScope.launch {
            val agent = ensureAgent()
            if (agent == null) {
                _state.value = _state.value.copy(errorMessage = "请先在设置中填写 API Key")
                return@launch
            }
            _state.value = merge(_state.value.copy(isStreaming = true, errorMessage = null))
            agent.prompt(text)
        }
    }

    override fun steer(text: String) {
        val agent = activeAgent ?: return
        agent.steer(text)
    }

    override fun abort() {
        activeAgent?.abort()
        _state.value = merge(_state.value.copy(isStreaming = false))
    }

    override fun resolveConfirmation(requestId: String, decision: ConfirmationDecision) {
        broker.resolve(requestId, decision)
    }

    override suspend fun newSession() {
        if (closed) return
        broker.cancelAll()
        replaceAgent(null)
        val session = sessionRepository.create(currentSettings().model)
        currentSession = session
        resetTracking()
        val settings = currentSettings()
        if (settings.isConfigured) {
            val agent = buildAgent(settings, session, emptyList())
            replaceAgent(agent)
            _state.value = merge(agent.state.value)
        } else {
            _state.value = AgentState(sessionId = session.sessionId)
        }
        refreshSessions()
    }

    override suspend fun openSession(sessionId: String) {
        if (closed) return
        val session = sessionRepository.open(sessionId) ?: return
        broker.cancelAll()
        replaceAgent(null)
        currentSession = session
        val messages = sessionRepository.messages(session)
        resetTracking()
        val settings = currentSettings()
        if (settings.isConfigured) {
            val agent = buildAgent(settings, session, messages)
            replaceAgent(agent)
            _state.value = merge(agent.state.value)
        } else {
            _state.value = AgentState(sessionId = session.sessionId, messages = messages)
        }
    }

    override suspend fun refreshSessions() {
        _sessions.value = sessionRepository.list()
    }

    override suspend fun compact(focus: String?): Boolean {
        val agent = activeAgent ?: return false
        return agent.compactNow(focus)
    }

    override suspend fun updateSettings(newSettings: AppSettings) {
        settingsStore.save(newSettings)
    }

    override fun close() {
        if (closed) return
        closed = true
        broker.close()
        activeAgent?.abort()
        activeAgent = null
        collectors.forEach { it.cancel() }
        collectors = emptyList()
        shell.killAll()
        engineScope.cancel()
    }

    override fun toolNames(): List<String> = assembledTools.map { it.spec.name }

    private suspend fun ensureAgent(): Agent? {
        val settings = currentSettings()
        if (!settings.isConfigured) return null
        val existing = activeAgent
        if (existing != null && (existing.state.value.isStreaming || appliedSettings == settings)) return existing
        val messages = existing?.state?.value?.messages.orEmpty()
        val session = currentSession ?: sessionRepository.create(settings.model).also { currentSession = it }
        val agent = buildAgent(settings, session, messages)
        if (existing != null) _state.value = merge(_state.value.copy(messages = messages))
        replaceAgent(agent)
        _state.value = merge(agent.state.value)
        return agent
    }

    private suspend fun buildAgent(settings: AppSettings, session: SessionStore, messages: List<ChatMessage>): Agent {
        val initialState = AgentInitialState(
            systemPrompt = if (messages.isEmpty()) buildSystemPrompt(settings) else "",
            messages = messages,
            sessionId = session.sessionId,
        )
        val provider = providerFactory(settings)
        val tools = buildTools()
        assembledTools = tools
        return Agent(
            initialState = initialState,
            config = settings.toAgentConfig(),
            provider = provider,
            tools = tools,
            scope = engineScope,
            session = session,
            compactor = compactorFactory(provider, settings),
        )
    }

    private fun buildTools(): List<AgentTool> =
        toolFactory?.invoke(broker) ?: ToolSetFactory.assemble(workspace, shell, broker)

    private suspend fun buildSystemPrompt(settings: AppSettings): String {
        val environment = EnvironmentInfo(
            cwd = workspace.rootPath,
            os = osName,
            date = clock.nowIso().take(10),
            extraInstructions = settings.extraInstructions.takeIf { it.isNotBlank() },
        )
        return promptBuilderFactory(environment).build(environment)
    }

    private fun replaceAgent(agent: Agent?) {
        activeAgent?.abort()
        collectors.forEach { it.cancel() }
        collectors = emptyList()
        activeAgent = agent
        if (agent == null) return
        appliedSettings = currentSettings()
        val stateJob = engineScope.launch {
            agent.state.collect { snapshot -> _state.value = merge(snapshot) }
        }
        val eventJob = engineScope.launch {
            agent.events.collect { event ->
                onAgentEvent(event)
                _events.emit(event)
            }
        }
        collectors = listOf(stateJob, eventJob)
    }

    private suspend fun onAgentEvent(event: AgentEvent) {
        when (event) {
            is AgentEvent.MessageUpdate -> {
                trackedStreaming = event.message
                _state.value = merge(_state.value.copy(streamingMessage = event.message))
            }
            is AgentEvent.MessageEnd -> {
                trackedStreaming = null
                _state.value = merge(_state.value.copy(streamingMessage = null))
            }
            is AgentEvent.ToolExecutionStart -> {
                trackedPending += event.toolCallId
                _state.value = merge(_state.value.copy(pendingToolCalls = trackedPending.toSet()))
            }
            is AgentEvent.ToolExecutionEnd -> {
                trackedPending -= event.toolCallId
                _state.value = merge(_state.value.copy(pendingToolCalls = trackedPending.toSet()))
            }
            is AgentEvent.Cost -> {
                trackedCostUsd = maxOf(trackedCostUsd, event.totalCostUsd)
                _state.value = merge(_state.value)
            }
            is AgentEvent.AgentEnd -> {
                trackedStreaming = null
                trackedPending.clear()
                _state.value = merge(
                    _state.value.copy(isStreaming = false, streamingMessage = null, pendingToolCalls = emptySet()),
                )
            }
            is AgentEvent.TurnEnd -> {
                trackedStreaming = null
                _state.value = merge(_state.value.copy(streamingMessage = null))
            }
            else -> Unit
        }
    }

    private fun merge(source: AgentState): AgentState = source.copy(
        totalCostUsd = maxOf(source.totalCostUsd, trackedCostUsd),
        contextTokens = if (source.contextTokens > 0) {
            source.contextTokens
        } else {
            TokenEstimator.estimateMessages(source.messages)
        },
    )

    private fun resetTracking() {
        trackedStreaming = null
        trackedPending.clear()
        trackedCostUsd = 0.0
    }

    private fun currentSettings(): AppSettings = settingsStore.settings.value
}

private fun AppSettings.toAgentConfig(): AgentConfig = AgentConfig(
    model = model,
    contextWindow = contextWindow,
    maxOutputTokens = maxOutputTokens,
    autoCompactRatio = autoCompactRatio,
    keepRecentTokens = keepRecentTokens,
    maxTurns = maxTurns,
    requestTimeoutMs = requestTimeoutMs,
)
