package com.mini.pi.core.session

import com.mini.pi.core.ChatMessage
import com.mini.pi.core.CompactionEntry
import com.mini.pi.core.MessageEntry
import com.mini.pi.core.MessageRole
import com.mini.pi.core.ModelChangeEntry
import com.mini.pi.core.SessionEntry
import com.mini.pi.core.SessionInfoEntry
import com.mini.pi.core.SessionProjection
import com.mini.pi.core.Usage
import com.mini.pi.core.UsageEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionProjectionTest {
    private fun user(id: String, content: String, parentId: String? = null): MessageEntry =
        MessageEntry(id, parentId, 1L, ChatMessage.user(content))

    private fun assistant(id: String, content: String, parentId: String? = null): MessageEntry =
        MessageEntry(id, parentId, 1L, ChatMessage.assistant(content))

    private fun compaction(id: String, summary: String, firstKeptEntryId: String?): CompactionEntry =
        CompactionEntry(id, null, 1L, summary, firstKeptEntryId, tokensBefore = 128)

    @Test
    fun `空条目投影为空`() {
        assertTrue(SessionProjection.project(emptyList()).isEmpty())
    }

    @Test
    fun `无压缩时只投影消息条目并保持顺序`() {
        val entries = listOf<SessionEntry>(
            user("m1", "第一句"),
            ModelChangeEntry("m2", "m1", 2L, "deepseek-reasoner"),
            assistant("m3", "回答", "m2"),
            UsageEntry("m4", "m3", 3L, Usage(inputTokens = 1, outputTokens = 2), costUsd = 0.1),
            SessionInfoEntry("m5", "m4", 4L, "theme", "dark"),
            user("m6", "第二句"),
        )

        val messages = SessionProjection.project(entries)

        assertEquals(listOf("第一句", "回答", "第二句"), messages.map { it.content })
        assertEquals(
            listOf(MessageRole.USER, MessageRole.ASSISTANT, MessageRole.USER),
            messages.map { it.role },
        )
    }

    @Test
    fun `压缩摘要作为首条用户消息且从锚点开始保留`() {
        val entries = listOf<SessionEntry>(
            user("m1", "旧问题"),
            assistant("m2", "旧回答"),
            compaction("c1", "旧对话摘要", firstKeptEntryId = "m3"),
            user("m3", "新问题", "m2"),
            assistant("m4", "新回答", "m3"),
        )

        val messages = SessionProjection.project(entries)

        assertEquals(3, messages.size)
        assertEquals(MessageRole.USER, messages.first().role)
        assertTrue(messages.first().content.contains("以下是更早对话的结构化摘要"))
        assertTrue(messages.first().content.contains("旧对话摘要"))
        assertEquals(listOf("新问题", "新回答"), messages.drop(1).map { it.content })
    }

    @Test
    fun `锚点不存在时退化为保留全部消息`() {
        val entries = listOf<SessionEntry>(
            user("m1", "旧1"),
            assistant("m2", "旧2"),
            compaction("c1", "摘要", firstKeptEntryId = "missing"),
            user("m3", "新1"),
        )

        val messages = SessionProjection.project(entries)

        assertEquals(4, messages.size)
        assertEquals(listOf("旧1", "旧2", "新1"), messages.drop(1).map { it.content })
    }

    @Test
    fun `锚点为空时同样保留全部消息`() {
        val entries = listOf<SessionEntry>(
            user("m1", "旧1"),
            compaction("c1", "摘要", firstKeptEntryId = null),
            user("m2", "新1"),
        )

        val messages = SessionProjection.project(entries)

        assertEquals(3, messages.size)
        assertEquals(listOf("旧1", "新1"), messages.drop(1).map { it.content })
    }

    @Test
    fun `多条压缩只使用最后一条摘要`() {
        val entries = listOf<SessionEntry>(
            user("m1", "早期"),
            compaction("c1", "摘要一", firstKeptEntryId = "m1"),
            user("m2", "中期"),
            compaction("c2", "摘要二", firstKeptEntryId = "m3"),
            user("m3", "最近"),
        )

        val messages = SessionProjection.project(entries)

        assertEquals(2, messages.size)
        assertTrue(messages.first().content.contains("摘要二"))
        assertFalse(messages.first().content.contains("摘要一"))
        assertEquals("最近", messages.last().content)
    }
}
