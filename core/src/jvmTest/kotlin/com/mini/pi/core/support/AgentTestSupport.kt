package com.mini.pi.core.support

import com.mini.pi.core.Agent
import com.mini.pi.core.AgentConfig
import com.mini.pi.core.AgentEvent
import com.mini.pi.core.AgentInitialState
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.CompactionOutcome
import com.mini.pi.core.Compactor
import com.mini.pi.core.NoopCompactor
import com.mini.pi.core.SessionEntry
import com.mini.pi.core.SessionStore
import com.mini.pi.core.TokenEstimator
import com.mini.pi.core.tool.AgentTool
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
fun TestScope.collectAgentEvents(agent: Agent): MutableList<AgentEvent> {
    val events = mutableListOf<AgentEvent>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        agent.events.collect { events += it }
    }
    return events
}

fun createAgent(
    provider: FakeLlmProvider,
    scope: TestScope,
    tools: List<AgentTool> = emptyList(),
    session: SessionStore? = null,
    compactor: Compactor = NoopCompactor,
    config: AgentConfig = testConfig(),
    initialState: AgentInitialState = AgentInitialState(),
): Agent = Agent(
    initialState = initialState,
    config = config,
    provider = provider,
    tools = tools,
    scope = scope,
    session = session,
    compactor = compactor,
    clock = FakeClock(),
)

class FakeCompactor(
    private val threshold: Int,
    private val outcomeFor: (List<ChatMessage>) -> CompactionOutcome?,
) : Compactor {
    var calls: Int = 0

    override fun estimateTokens(messages: List<ChatMessage>): Int = TokenEstimator.estimateMessages(messages)

    override fun shouldCompact(messages: List<ChatMessage>, config: AgentConfig): Boolean =
        messages.size >= threshold

    override suspend fun compact(
        messages: List<ChatMessage>,
        focus: String?,
        config: AgentConfig,
    ): CompactionOutcome? {
        calls += 1
        return outcomeFor(messages)
    }
}

class FailingSessionStore : SessionStore {
    override val sessionId: String = "failing"
    override fun newEntryId(): String = "e1"
    override suspend fun lastEntryId(): String? = null
    override suspend fun entries(): List<SessionEntry> = emptyList()

    override suspend fun append(entry: SessionEntry) {
        throw IOException("磁盘已满")
    }
}
