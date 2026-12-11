package com.mini.pi.ui.chat

import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.MessageRole
import com.mini.pi.core.ToolCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatUiStateTest {

    private val assistantWithTool = ChatMessage(
        role = MessageRole.ASSISTANT,
        content = "我来运行命令",
        toolCalls = listOf(ToolCall(id = "call-1", name = "bash", argumentsJson = "{\"command\":\"ls -la\"}")),
        createdAt = 1_000L,
    )

    private fun toolResult(content: String, isError: Boolean = false): ChatMessage = ChatMessage(
        role = MessageRole.TOOL,
        content = content,
        toolCallId = "call-1",
        toolName = "bash",
        isError = isError,
    )

    @Test
    fun assistantBubbleAndToolItemAreProjectedFromPersistedMessages() {
        val state = ChatUiState(messages = listOf(assistantWithTool, toolResult("file.txt")))
        val items = state.chatItems()
        assertEquals(2, items.size)
        assertTrue(items[0] is ChatListItem.Bubble)
        val tool = items[1] as ChatListItem.Tool
        assertEquals("call-1", tool.toolCallId)
        assertEquals("bash", tool.toolName)
        assertEquals("ls -la", tool.summary)
        assertEquals("file.txt", tool.output)
        assertFalse(tool.isError)
        assertFalse(tool.isPending)
    }

    @Test
    fun toolCallWithoutResultIsPendingWhenTracked() {
        val state = ChatUiState(
            messages = listOf(assistantWithTool),
            pendingToolCalls = setOf("call-1"),
        )
        val tool = state.chatItems().filterIsInstance<ChatListItem.Tool>().single()
        assertTrue(tool.isPending)
        assertEquals(null, tool.output)
    }

    @Test
    fun toolCallWithoutResultIsNotPendingWhenUntracked() {
        val state = ChatUiState(messages = listOf(assistantWithTool))
        val tool = state.chatItems().filterIsInstance<ChatListItem.Tool>().single()
        assertFalse(tool.isPending)
    }

    @Test
    fun erroredToolResultIsProjected() {
        val state = ChatUiState(messages = listOf(assistantWithTool, toolResult("permission denied", isError = true)))
        val tool = state.chatItems().filterIsInstance<ChatListItem.Tool>().single()
        assertTrue(tool.isError)
        assertEquals("permission denied", tool.output)
    }

    @Test
    fun orphanToolMessageFallsBackToBubble() {
        val orphan = ChatMessage(role = MessageRole.TOOL, content = "stale", toolCallId = "missing")
        val state = ChatUiState(messages = listOf(orphan))
        val items = state.chatItems()
        assertEquals(1, items.size)
        val bubble = items.single() as ChatListItem.Bubble
        assertEquals("stale", bubble.message.content)
    }

    @Test
    fun liveToolsAreAppendedWhenNotPersisted() {
        val state = ChatUiState(
            messages = emptyList(),
            liveTools = listOf(
                ToolExecutionUi(
                    toolCallId = "live-1",
                    toolName = "read",
                    argumentsJson = "{\"path\":\"AGENTS.md\"}",
                    isPending = false,
                    output = "content",
                ),
            ),
        )
        val tool = state.chatItems().filterIsInstance<ChatListItem.Tool>().single()
        assertEquals("live-1", tool.toolCallId)
        assertEquals("AGENTS.md", tool.summary)
        assertEquals("content", tool.output)
    }

    @Test
    fun toolArgumentsSummaryExtractsKnownArgument() {
        assertEquals("ls -la", toolArgumentsSummary("{\"command\":\"ls -la\"}"))
        assertEquals("src/Main.kt", toolArgumentsSummary("{\"path\":\"src/Main.kt\"}"))
    }

    @Test
    fun toolArgumentsSummaryTruncatesLongValues() {
        val longCommand = "a".repeat(120)
        val summary = toolArgumentsSummary("{\"command\":\"$longCommand\"}")
        assertEquals(81, summary.length)
        assertTrue(summary.endsWith("…"))
    }

    @Test
    fun toolArgumentsSummaryHandlesEmptyJson() {
        assertEquals("", toolArgumentsSummary("{}"))
        assertEquals("", toolArgumentsSummary(""))
    }

    @Test
    fun errorLabelPrefixIsTrimStartAware() {
        assertEquals("[model] ", ChatError(ErrorCategory.MODEL, "boom").label)
        assertEquals("", ChatError(ErrorCategory.TOOL, "  [tool] already prefixed").label)
        assertEquals("", ChatError(null, "no category").label)
    }
}
