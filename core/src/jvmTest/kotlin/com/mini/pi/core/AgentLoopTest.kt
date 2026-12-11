package com.mini.pi.core

import com.mini.pi.core.support.FakeLlmProvider
import com.mini.pi.core.tool.AgentLoopResult
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.core.support.FakeTool
import com.mini.pi.core.support.FakeTurn
import com.mini.pi.core.support.callTurn
import com.mini.pi.core.support.fakeSpec
import com.mini.pi.core.support.testConfig
import com.mini.pi.core.support.textTurn
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentLoopTest {

    @Test
    fun `C1 工具续跑直到模型不再调用工具`() = runTest {
        val provider = FakeLlmProvider(
            listOf(
                callTurn(ToolCall("call-1", "echo", "{}")),
                textTurn("完成", chunks = listOf("完", "成")),
            ),
        )
        val tool = FakeTool(fakeSpec("echo")) { call -> ToolResult(call.id, call.name, "echo-ok") }
        val (result, events) = runScenario(provider, listOf(tool))

        assertEquals(2, result.turns)
        assertEquals(2, provider.requests.size)
        assertEquals(1, events.count { it is AgentEvent.AgentStart })
        assertEquals(1, events.count { it is AgentEvent.AgentEnd })
        assertEquals(2, events.count { it is AgentEvent.TurnStart })
        assertEquals(2, events.count { it is AgentEvent.TurnEnd })
        assertEquals(1, tool.calls.size)
        assertEquals(
            listOf(MessageRole.USER, MessageRole.ASSISTANT, MessageRole.TOOL, MessageRole.ASSISTANT),
            result.messages.map { it.role },
        )
        assertEquals("echo-ok", result.messages[2].content)
        assertEquals("call-1", result.messages[2].toolCallId)
        assertEquals(StopReason.STOP, result.lastAssistant?.stopReason)
        assertEquals(3, provider.requests[1].messages.size)
    }

    @Test
    fun `C2 provider 错误不执行工具直接结束`() = runTest {
        val provider = FakeLlmProvider(listOf(FakeTurn.Failure(ErrorCategory.MODEL, "模型炸了", StopReason.ERROR)))
        val tool = FakeTool(fakeSpec("echo"))
        val (result, events) = runScenario(provider, listOf(tool))

        assertEquals(0, tool.calls.size)
        assertEquals(1, provider.requests.size)
        assertEquals(StopReason.ERROR, result.lastAssistant?.stopReason)
        assertEquals(1, events.count { it is AgentEvent.AgentEnd })
        assertEquals(1, events.count { it is AgentEvent.TurnEnd })
        assertTrue(events.any { it is AgentEvent.Failure && it.message == "模型炸了" })
    }

    @Test
    fun `C2 provider 中断不执行工具直接结束`() = runTest {
        val provider = FakeLlmProvider(listOf(FakeTurn.Failure(ErrorCategory.USER, "用户取消", StopReason.ABORTED)))
        val tool = FakeTool(fakeSpec("echo"))
        val (result, _) = runScenario(provider, listOf(tool))

        assertEquals(0, tool.calls.size)
        assertEquals(StopReason.ABORTED, result.lastAssistant?.stopReason)
    }

    @Test
    fun `C3 length 且带工具调用时整批作废并结束本轮`() = runTest {
        val provider = FakeLlmProvider(
            listOf(
                FakeTurn.Calls(
                    calls = listOf(ToolCall("c1", "echo", "{}"), ToolCall("c2", "echo2", "{}")),
                    content = "半截",
                    stopReason = StopReason.LENGTH,
                ),
            ),
        )
        val tool = FakeTool(fakeSpec("echo"))
        val tool2 = FakeTool(fakeSpec("echo2"))
        val (result, events) = runScenario(provider, listOf(tool, tool2))

        assertEquals(0, tool.calls.size)
        assertEquals(0, tool2.calls.size)
        assertEquals(1, provider.requests.size)
        assertEquals(1, result.turns)
        assertEquals(StopReason.LENGTH, result.lastAssistant?.stopReason)
        val results = result.messages.filter { it.role == MessageRole.TOOL }
        assertEquals(2, results.size)
        assertTrue(results.all { it.isError })
        assertTrue(results.all { it.content.contains("未执行") })
        assertEquals(1, events.count { it is AgentEvent.TurnEnd })
    }

    @Test
    fun `C4 length 且无工具调用时保留文本并结束`() = runTest {
        val provider = FakeLlmProvider(listOf(FakeTurn.Text("未写完", stopReason = StopReason.LENGTH)))
        val (result, events) = runScenario(provider)

        assertEquals(1, provider.requests.size)
        assertEquals(StopReason.LENGTH, result.lastAssistant?.stopReason)
        assertEquals("未写完", result.lastAssistant?.content)
        assertTrue(events.none { it is AgentEvent.Failure })
    }

    @Test
    fun `C6 工具全部 terminate 时跳过续跑请求`() = runTest {
        val provider = FakeLlmProvider(listOf(callTurn(ToolCall("c1", "a", "{}"), ToolCall("c2", "b", "{}"))))
        val toolA = FakeTool(fakeSpec("a")) { call -> ToolResult(call.id, call.name, "ok", terminate = true) }
        val toolB = FakeTool(fakeSpec("b")) { call -> ToolResult(call.id, call.name, "ok", terminate = true) }
        val (result, events) = runScenario(provider, listOf(toolA, toolB))

        assertEquals(1, provider.requests.size)
        assertEquals(1, result.turns)
        assertEquals(1, events.count { it is AgentEvent.TurnEnd })
    }

    @Test
    fun `C6 部分 terminate 时继续请求模型`() = runTest {
        val provider = FakeLlmProvider(
            listOf(callTurn(ToolCall("c1", "a", "{}"), ToolCall("c2", "b", "{}")), textTurn("done")),
        )
        val toolA = FakeTool(fakeSpec("a")) { call -> ToolResult(call.id, call.name, "ok", terminate = true) }
        val toolB = FakeTool(fakeSpec("b")) { call -> ToolResult(call.id, call.name, "ok") }
        val (result, _) = runScenario(provider, listOf(toolA, toolB))

        assertEquals(2, provider.requests.size)
        assertEquals(2, result.turns)
    }

    @Test
    fun `C8 stopReason 为 stop 但带工具调用时抛非法响应且不写半截历史`() = runTest {
        val provider = FakeLlmProvider(
            listOf(FakeTurn.Calls(listOf(ToolCall("c1", "echo", "{}")), stopReason = StopReason.STOP)),
        )
        val tool = FakeTool(fakeSpec("echo"))
        val loop = AgentLoop(testConfig(), provider, listOf(tool))
        val events = mutableListOf<AgentEvent>()
        var thrown: PicoException? = null
        try {
            loop.run(emptyList(), listOf(ChatMessage.user("hi"))) { events += it }
        } catch (error: PicoException) {
            thrown = error
        }

        assertNotNull(thrown)
        assertEquals(ErrorCategory.MODEL, thrown?.category)
        assertTrue(thrown?.message.orEmpty().contains("非法响应"))
        assertEquals(0, tool.calls.size)
        assertTrue(events.none { it is AgentEvent.MessageEnd && it.message.role == MessageRole.ASSISTANT })
        assertTrue(events.none { it is AgentEvent.AgentEnd })
    }

    @Test
    fun `C9 事件顺序与并行工具结果按模型顺序`() = runTest {
        val completionOrder = mutableListOf<String>()
        fun delayedTool(name: String, millis: Long): FakeTool = FakeTool(fakeSpec(name)) { call ->
            delay(millis)
            completionOrder += name
            ToolResult(call.id, call.name, "ok-$name")
        }
        val provider = FakeLlmProvider(
            listOf(
                callTurn(ToolCall("c1", "a", "{}"), ToolCall("c2", "b", "{}"), ToolCall("c3", "c", "{}")),
                textTurn("完成", chunks = listOf("完", "成")),
            ),
        )
        val (result, events) = runScenario(
            provider,
            listOf(delayedTool("a", 30), delayedTool("b", 10), delayedTool("c", 20)),
        )

        assertEquals(listOf("b", "c", "a"), completionOrder)
        val toolContents = result.messages.filter { it.role == MessageRole.TOOL }.map { it.content }
        assertEquals(listOf("ok-a", "ok-b", "ok-c"), toolContents)

        fun indexOf(predicate: (AgentEvent) -> Boolean): Int = events.indexOfFirst(predicate)
        assertTrue(events.first() is AgentEvent.AgentStart)
        assertTrue(events.last() is AgentEvent.AgentEnd)
        val userStart = indexOf { it is AgentEvent.MessageStart && it.message.role == MessageRole.USER }
        val userEnd = indexOf { it is AgentEvent.MessageEnd && it.message.role == MessageRole.USER }
        val assistantStart = indexOf { it is AgentEvent.MessageStart && it.message.role == MessageRole.ASSISTANT }
        val firstUpdate = indexOf { it is AgentEvent.MessageUpdate }
        val assistantEnd = indexOf { it is AgentEvent.MessageEnd && it.message.role == MessageRole.ASSISTANT }
        val firstToolStart = indexOf { it is AgentEvent.ToolExecutionStart }
        val firstTurnEnd = indexOf { it is AgentEvent.TurnEnd }
        assertTrue(userStart in 0 until userEnd)
        assertTrue(userEnd < assistantStart)
        assertTrue(assistantStart < firstUpdate)
        assertTrue(firstUpdate < assistantEnd)
        assertTrue(assistantEnd < firstToolStart)
        assertTrue(firstToolStart < firstTurnEnd)
        assertEquals(2, events.count { it is AgentEvent.MessageStart && it.message.role == MessageRole.ASSISTANT })
        assertEquals(2, events.count { it is AgentEvent.TurnStart })
        assertTrue(events.filterIsInstance<AgentEvent.ToolExecutionEnd>().map { it.result.content } == listOf("ok-b", "ok-c", "ok-a"))
    }

    @Test
    fun `maxTurns 达到后不再请求模型`() = runTest {
        val provider = FakeLlmProvider(
            listOf(callTurn(ToolCall("c1", "echo", "{}")), textTurn("不应到达")),
        )
        val tool = FakeTool(fakeSpec("echo")) { call -> ToolResult(call.id, call.name, "ok") }
        val loop = AgentLoop(testConfig(maxTurns = 1), provider, listOf(tool))
        val result = loop.run(emptyList(), listOf(ChatMessage.user("hi"))) { }

        assertEquals(1, provider.requests.size)
        assertEquals(1, result.turns)
    }

    @Test
    fun `无法继续时抛 USER 错误`() = runTest {
        val loop = AgentLoop(testConfig(), FakeLlmProvider(emptyList()), emptyList())
        var thrown: PicoException? = null
        try {
            loop.run(emptyList(), emptyList()) { }
        } catch (error: PicoException) {
            thrown = error
        }
        assertEquals(ErrorCategory.USER, thrown?.category)

        var second: PicoException? = null
        try {
            loop.run(listOf(ChatMessage.user("q"), ChatMessage.assistant("a")), emptyList()) { }
        } catch (error: PicoException) {
            second = error
        }
        assertEquals(ErrorCategory.USER, second?.category)
    }

    @Test
    fun `工具参数非法时返回 isError 结果并继续`() = runTest {
        val provider = FakeLlmProvider(
            listOf(callTurn(ToolCall("c1", "echo", "not-json")), textTurn("ok")),
        )
        val tool = FakeTool(fakeSpec("echo"))
        val (result, _) = runScenario(provider, listOf(tool))

        assertEquals(0, tool.calls.size)
        val toolResult = result.messages.first { it.role == MessageRole.TOOL }
        assertTrue(toolResult.isError)
        assertTrue(toolResult.content.contains("参数"))
        assertFalse(result.messages.isEmpty())
    }

    private suspend fun runScenario(
        provider: FakeLlmProvider,
        tools: List<AgentTool> = emptyList(),
    ): Pair<AgentLoopResult, List<AgentEvent>> {
        val loop = AgentLoop(testConfig(), provider, tools)
        val events = mutableListOf<AgentEvent>()
        val result = loop.run(emptyList(), listOf(ChatMessage.user("hi"))) { events += it }
        return result to events
    }
}
