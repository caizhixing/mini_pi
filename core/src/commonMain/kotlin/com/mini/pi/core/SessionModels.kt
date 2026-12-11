package com.mini.pi.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 会话文件里的条目。append-only：每条新事件追加一行，从不改写已有行。
 */
@Serializable
sealed interface SessionEntry {
    val id: String
    val parentId: String?
    val timestamp: Long
}

@Serializable
@SerialName("message")
data class MessageEntry(
    override val id: String,
    override val parentId: String?,
    override val timestamp: Long,
    val message: ChatMessage,
) : SessionEntry

@Serializable
@SerialName("model_change")
data class ModelChangeEntry(
    override val id: String,
    override val parentId: String?,
    override val timestamp: Long,
    val model: String,
) : SessionEntry

@Serializable
@SerialName("usage")
data class UsageEntry(
    override val id: String,
    override val parentId: String?,
    override val timestamp: Long,
    val usage: Usage,
    val costUsd: Double = 0.0,
) : SessionEntry

@Serializable
@SerialName("compaction")
data class CompactionEntry(
    override val id: String,
    override val parentId: String?,
    override val timestamp: Long,
    val summary: String,
    val firstKeptEntryId: String?,
    val tokensBefore: Int,
    val systemMessage: String? = null,
) : SessionEntry

@Serializable
@SerialName("session_info")
data class SessionInfoEntry(
    override val id: String,
    override val parentId: String?,
    override val timestamp: Long,
    val key: String,
    val value: String,
) : SessionEntry

@Serializable
data class SessionHeader(
    val type: String = "session_header",
    val version: Int = 1,
    val id: String,
    val cwd: String,
    val createdAt: Long,
    val model: String,
    val appVersion: String = "0.1.0",
)

/**
 * 会话 JSONL 的序列化配置，读写必须共用同一份。
 */
object SessionJson {
    val json: Json = Json {
        classDiscriminator = "type"
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
}

/**
 * 会话持久化接口。Agent 只依赖这个接口，实际实现由 jvmMain 提供。
 */
interface SessionStore {
    val sessionId: String

    suspend fun append(entry: SessionEntry)

    suspend fun entries(): List<SessionEntry>

    suspend fun lastEntryId(): String?

    fun newEntryId(): String

    suspend fun messages(): List<ChatMessage> = SessionProjection.project(entries())
}

/**
 * 条目链 → 模型可见的 messages。压缩只影响投影，不删除条目。
 * 单层压缩：取最后一条 compaction，摘要 + firstKeptEntryId 之后的原文。
 */
object SessionProjection {
    fun project(entries: List<SessionEntry>): List<ChatMessage> {
        if (entries.isEmpty()) return emptyList()
        val lastCompaction = entries.lastOrNull { it is CompactionEntry } as? CompactionEntry
        if (lastCompaction == null) {
            return entries.filterIsInstance<MessageEntry>().map { it.message }
        }

        val keptStart = lastCompaction.firstKeptEntryId?.let { id -> entries.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 } ?: entries.size
        val kept = entries.drop(keptStart).filterIsInstance<MessageEntry>().map { it.message }
        val summaryMessage = ChatMessage.user(
            "以下是更早对话的结构化摘要，请据此继续工作：\n\n${lastCompaction.summary}",
        )
        return listOf(summaryMessage) + kept
    }
}

/**
 * 内存会话，测试与首次运行的兜底实现。
 */
class InMemorySessionStore(
    override val sessionId: String = "mem-${SystemClock.nowMillis()}",
) : SessionStore {
    private val entries = mutableListOf<SessionEntry>()
    private var counter = 0

    override suspend fun append(entry: SessionEntry) {
        entries += entry
    }

    override suspend fun entries(): List<SessionEntry> = entries.toList()

    override suspend fun lastEntryId(): String? = entries.lastOrNull()?.id

    override fun newEntryId(): String = "e${++counter}-$sessionId"
}
