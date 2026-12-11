package com.mini.pi.core

import com.mini.pi.core.support.FailingSessionStore
import com.mini.pi.core.support.FakeCompactor
import com.mini.pi.core.support.FakeLlmProvider
import com.mini.pi.core.support.FakeTool
import com.mini.pi.core.support.FakeTurn
import com.mini.pi.core.support.callTurn
import com.mini.pi.core.support.collectAgentEvents
import com.mini.pi.core.support.createAgent
import com.mini.pi.core.support.fakeSpec
import com.mini.pi.core.support.testConfig
import com.mini.pi.core.support.textTurn
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AgentTest {

    @Test
    fun `C5 steering 在下一次请求前注入到工具结果之后`() = runTest {
        var agentRef: Agent? = null
        val tool = FakeTool(fakeSpec("echo")) { call ->
            agentRef?.steer("补充：继续")
            ToolResult(call.id, call.name, "ok")
        }
        val provider = FakeLlmProvider(listOf(callTurn(ToolCall("c1", "echo", "{}")), textTurn("done")))
        val agent = createAgent(provider, this, tools = listOf(tool))
        agentRef = agent
        val events = collectAgentEvents(agent)
        agent.prompt("开始").join()

        assertEquals(2, provider.requests.size)
        val second = provider.requests[1].messages
        assertEquals(MessageRole.TOOL, second[2].role)
        assertEquals(MessageRole.USER, second[3].role)
        assertEquals("补充：继续", second[3].content)
        assertEquals(
            listOf(MessageRole.USER, MessageRole.ASSISTANT, MessageRole.TOOL, MessageRole.USER, MessageRole.ASSISTANT),
            agent.state.value.messages.map { it.role },
        )
        val secondTurnStart = events.indexOfLast { it is AgentEvent.TurnStart }
        val steeringEnd = events.indexOfFirst {
            it is AgentEvent.MessageEnd && it.message.content == "补充：继续"
        }
        assertTrue(secondTurnStart < steeringEnd)
    }

    @Test
    fun `C5 followUp 在 agent_end 之后开启新一轮 run`() = runTest {
        val provider = FakeLlmProvider(listOf(textTurn("一"), textTurn("二")))
        val agent = createAgent(provider, this)
        val events = mutableListOf<AgentEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            agent.events.collect { event ->
                events += event
                if (event is AgentEvent.AgentEnd && events.count { it is AgentEvent.AgentEnd } == 1) {
                    agent.followUp("继续")
                }
            }
        }
        agent.prompt("开始").join()

        assertEquals(2, events.count { it is AgentEvent.AgentStart })
        assertEquals(2, events.count { it is AgentEvent.AgentEnd })
        assertEquals(2, provider.requests.size)
        val firstEnd = events.indexOfFirst { it is AgentEvent.AgentEnd }
        val secondStart = events.indexOfLast { it is AgentEvent.AgentStart }
        assertTrue(firstEnd < secondStart)
        assertEquals(2, agent.state.value.messages.count { it.role == MessageRole.USER })
    }

    @Test
    fun `C7 abort 取消工具并且不再请求模型`() = runTest {
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val tool = FakeTool(fakeSpec("slow")) {
            started.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                cancelled.complete(Unit)
            }
        }
        val provider = FakeLlmProvider(
            listOf(callTurn(ToolCall("c1", "slow", "{}")), textTurn("不应到达")),
        )
        val agent = createAgent(provider, this, tools = listOf(tool))
        val events = collectAgentEvents(agent)
        val job = agent.prompt("开始")
        started.await()
        agent.abort()
        job.join()

        assertTrue(cancelled.isCompleted)
        assertEquals(1, provider.requests.size)
        val current = agent.state.value
        assertEquals(StopReason.ABORTED, current.lastStopReason)
        assertFalse(current.isStreaming)
        assertTrue(current.pendingToolCalls.isEmpty())
        assertEquals(
            listOf(MessageRole.USER, MessageRole.ASSISTANT, MessageRole.TOOL),
            current.messages.map { it.role },
        )
        val toolCall = current.messages[1].toolCalls.single()
        val toolResult = current.messages[2]
        assertEquals(toolCall.id, toolResult.toolCallId)
        assertTrue(toolResult.isError)
        assertTrue(toolResult.content.contains("Operation aborted"))
        assertTrue(events.any { it is AgentEvent.Failure && it.category == ErrorCategory.USER })
        assertTrue(events.any { it is AgentEvent.AgentEnd })
    }

    @Test
    fun `abort 后再次 prompt 时工具调用与结果保持配对`() = runTest {
        val started = CompletableDeferred<Unit>()
        val tool = FakeTool(fakeSpec("slow")) {
            started.complete(Unit)
            awaitCancellation()
        }
        val provider = FakeLlmProvider(listOf(callTurn(ToolCall("c1", "slow", "{}")), textTurn("恢复")))
        val agent = createAgent(provider, this, tools = listOf(tool))
        val job = agent.prompt("开始")
        started.await()
        agent.abort()
        job.join()
        agent.prompt("继续").join()

        assertEquals(2, provider.requests.size)
        val second = provider.requests[1].messages
        val assistantIndex = second.indexOfFirst {
            it.role == MessageRole.ASSISTANT && it.toolCalls.any { call -> call.id == "c1" }
        }
        assertTrue(assistantIndex >= 0)
        assertEquals("c1", second[assistantIndex + 1].toolCallId)
        assertTrue(second[assistantIndex + 1].isError)
        assertEquals(MessageRole.USER, second[assistantIndex + 2].role)
        assertEquals("继续", second[assistantIndex + 2].content)
    }

    @Test
    fun `X1 触发自动压缩时请求使用摘要加保留消息`() = runTest {
        val initial = AgentInitialState(systemPrompt = "系统")
        val session = InMemorySessionStore("session-1")
        val compactor = FakeCompactor(threshold = 2) { messages ->
            CompactionOutcome("旧对话摘要", listOf(messages.last()), tokensBefore = 120)
        }
        val provider = FakeLlmProvider(listOf(textTurn("done")))
        val agent = createAgent(
            provider = provider,
            scope = this,
            session = session,
            compactor = compactor,
            config = testConfig(maxTurns = 1),
            initialState = initial,
        )
        val events = collectAgentEvents(agent)
        agent.prompt("开始").join()

        assertEquals(1, compactor.calls)
        val request = provider.requests[0].messages
        assertEquals(3, request.size)
        assertEquals(MessageRole.SYSTEM, request[0].role)
        assertEquals("系统", request[0].content)
        assertTrue(request[1].content.contains("旧对话摘要"))
        assertEquals("开始", request[2].content)
        assertTrue(events.any { it is AgentEvent.Compaction })
        val entry = session.entries().filterIsInstance<CompactionEntry>().firstOrNull()
        assertNotNull(entry)
        assertEquals("旧对话摘要", entry?.summary)
        assertNotNull(entry?.firstKeptEntryId)
    }

    @Test
    fun `压缩后请求首条仍为系统提示词`() = runTest {
        val initial = AgentInitialState(
            systemPrompt = "系统",
            messages = listOf(ChatMessage.user("旧1"), ChatMessage.user("旧2")),
        )
        val compactor = FakeCompactor(threshold = 1_000) { messages ->
            CompactionOutcome("摘要", listOf(messages.last()), tokensBefore = 300)
        }
        val provider = FakeLlmProvider(listOf(textTurn("done")))
        val agent = createAgent(
            provider = provider,
            scope = this,
            compactor = compactor,
            config = testConfig(maxTurns = 1),
            initialState = initial,
        )
        val events = collectAgentEvents(agent)
        assertTrue(agent.compactNow())
        agent.prompt("开始").join()

        assertTrue(events.any { it is AgentEvent.Compaction })
        val request = provider.requests[0].messages
        assertEquals(4, request.size)
        assertEquals(MessageRole.SYSTEM, request[0].role)
        assertEquals("系统", request[0].content)
        assertTrue(request[1].content.contains("摘要"))
        assertEquals("旧2", request[2].content)
        assertEquals("开始", request[3].content)
    }

    @Test
    fun `resume 后请求首条仍为系统提示词`() = runTest {
        val initial = AgentInitialState(
            systemPrompt = "系统",
            messages = listOf(ChatMessage.user("旧对话")),
        )
        val provider = FakeLlmProvider(listOf(textTurn("done")))
        val agent = createAgent(
            provider = provider,
            scope = this,
            config = testConfig(maxTurns = 1),
            initialState = initial,
        )
        agent.prompt("继续").join()

        val request = provider.requests[0].messages
        assertEquals(3, request.size)
        assertEquals(MessageRole.SYSTEM, request[0].role)
        assertEquals("系统", request[0].content)
        assertEquals("旧对话", request[1].content)
        assertEquals("继续", request[2].content)
    }

    @Test
    fun `S4 会话写入失败时上报 session 错误且不中断运行`() = runTest {
        val provider = FakeLlmProvider(listOf(textTurn("done")))
        val agent = createAgent(provider, this, session = FailingSessionStore())
        val events = collectAgentEvents(agent)
        agent.prompt("开始").join()

        val failure = events.filterIsInstance<AgentEvent.Failure>().firstOrNull {
            it.category == ErrorCategory.SESSION
        }
        assertNotNull(failure)
        assertTrue(failure?.message?.startsWith("[session]") == true)
        assertEquals(
            listOf(MessageRole.USER, MessageRole.ASSISTANT),
            agent.state.value.messages.map { it.role },
        )
        assertEquals(StopReason.STOP, agent.state.value.lastStopReason)
    }

    @Test
    fun `压缩失败时保持原历史`() = runTest {
        val initial = AgentInitialState(messages = listOf(ChatMessage.user("旧1"), ChatMessage.user("旧2")))
        val compactor = FakeCompactor(threshold = 3) { null }
        val provider = FakeLlmProvider(listOf(textTurn("done")))
        val agent = createAgent(
            provider = provider,
            scope = this,
            compactor = compactor,
            config = testConfig(maxTurns = 1),
            initialState = initial,
        )
        val events = collectAgentEvents(agent)
        agent.prompt("开始").join()

        assertEquals(1, compactor.calls)
        assertEquals(3, provider.requests[0].messages.size)
        assertEquals("旧1", provider.requests[0].messages[0].content)
        assertTrue(events.none { it is AgentEvent.Compaction })
    }

    @Test
    fun `状态按事件投影流式消息待执行工具与累计成本`() = runTest {
        var pendingDuringTool: Set<String> = emptySet()
        var agentRef: Agent? = null
        val tool = FakeTool(fakeSpec("echo")) { call ->
            pendingDuringTool = agentRef?.state?.value?.pendingToolCalls ?: emptySet()
            ToolResult(call.id, call.name, "ok")
        }
        val provider = FakeLlmProvider(
            listOf(callTurn(ToolCall("c1", "echo", "{}")), textTurn("ab", chunks = listOf("a", "b"))),
        )
        val agent = createAgent(provider, this, tools = listOf(tool))
        agentRef = agent
        val streamedContents = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            agent.events.collect { event ->
                if (event is AgentEvent.MessageUpdate) {
                    val content = agent.state.value.streamingMessage?.content.orEmpty()
                    if (content.isNotEmpty()) streamedContents += content
                }
            }
        }
        agent.prompt("开始").join()

        assertTrue(pendingDuringTool.contains("c1"))
        val current = agent.state.value
        assertTrue(current.pendingToolCalls.isEmpty())
        assertNull(current.streamingMessage)
        assertEquals(listOf("ab"), streamedContents)
        assertEquals(2, current.turnCount)
        assertEquals(Usage(inputTokens = 20, outputTokens = 10), current.totalUsage)
        assertEquals(testConfig().pricing.cost(Usage(inputTokens = 20, outputTokens = 10)), current.totalCostUsd, 1e-12)
        assertTrue(current.contextTokens > 0)
        assertEquals(StopReason.STOP, current.lastStopReason)
        assertFalse(current.isStreaming)
    }

    @Test
    fun `会话按 transcript 顺序追加消息条目`() = runTest {
        val session = InMemorySessionStore("session-2")
        val provider = FakeLlmProvider(
            listOf(callTurn(ToolCall("c1", "echo", "{}")), textTurn("done")),
        )
        val tool = FakeTool(fakeSpec("echo")) { call -> ToolResult(call.id, call.name, "ok") }
        val agent = createAgent(provider, this, session = session, tools = listOf(tool))
        agent.prompt("开始").join()

        val entries = session.entries().filterIsInstance<MessageEntry>()
        assertEquals(agent.state.value.messages.size, entries.size)
        assertEquals(agent.state.value.messages.map { it.content }, entries.map { it.message.content })
        var parent: String? = null
        for (entry in entries) {
            assertEquals(parent, entry.parentId)
            parent = entry.id
        }
    }

    @Test
    fun `无 session 时正常跑完一轮`() = runTest {
        val provider = FakeLlmProvider(listOf(textTurn("done")))
        val agent = createAgent(provider, this, session = null)
        agent.prompt("开始").join()

        assertEquals(2, agent.state.value.messages.size)
        assertFalse(agent.state.value.isStreaming)
    }

    @Test
    fun `C2 模型错误时状态记录错误并结束`() = runTest {
        val provider = FakeLlmProvider(listOf(FakeTurn.Failure(ErrorCategory.MODEL, "模型炸了", StopReason.ERROR)))
        val agent = createAgent(provider, this)
        val events = collectAgentEvents(agent)
        agent.prompt("开始").join()

        assertEquals("模型炸了", agent.state.value.errorMessage)
        assertEquals(StopReason.ERROR, agent.state.value.lastStopReason)
        assertFalse(agent.state.value.isStreaming)
        assertTrue(events.any { it is AgentEvent.Failure })
        assertTrue(events.any { it is AgentEvent.AgentEnd })
    }

    @Test
    fun `C8 非法响应不写半截历史`() = runTest {
        val provider = FakeLlmProvider(
            listOf(FakeTurn.Calls(listOf(ToolCall("c1", "echo", "{}")), stopReason = StopReason.STOP)),
        )
        val agent = createAgent(provider, this)
        val events = collectAgentEvents(agent)
        agent.prompt("开始").join()

        assertEquals(listOf(MessageRole.USER), agent.state.value.messages.map { it.role })
        assertNotNull(agent.state.value.errorMessage)
        assertFalse(agent.state.value.isStreaming)
        assertTrue(events.any { it is AgentEvent.Failure && it.category == ErrorCategory.MODEL })
    }

    @Test
    fun `reset 清空历史与状态`() = runTest {
        val provider = FakeLlmProvider(listOf(textTurn("done")))
        val agent = createAgent(provider, this)
        agent.prompt("开始").join()
        agent.steer("残留")
        agent.reset()

        assertEquals(emptyList<ChatMessage>(), agent.state.value.messages)
        assertFalse(agent.state.value.isStreaming)
        assertEquals(0, agent.state.value.turnCount)
    }

}
