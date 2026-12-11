package com.mini.pi.core.internal

import com.mini.pi.core.ChatMessage
import com.mini.pi.core.Clock
import com.mini.pi.core.CompactionEntry
import com.mini.pi.core.MessageEntry
import com.mini.pi.core.SessionEntry
import com.mini.pi.core.SessionStore
import kotlinx.coroutines.CancellationException

internal class SessionAppender(
    private val store: SessionStore?,
    private val clock: Clock,
    private val onFailure: suspend (Exception) -> Unit,
) {
    var lastEntryId: String? = null
        private set

    suspend fun appendMessage(message: ChatMessage): String? {
        val currentStore = store ?: return null
        return append { id ->
            MessageEntry(
                id = id,
                parentId = lastEntryId ?: currentStore.lastEntryId(),
                timestamp = clock.nowMillis(),
                message = message,
            )
        }
    }

    suspend fun appendCompaction(summary: String, firstKeptEntryId: String?, tokensBefore: Int) {
        val currentStore = store ?: return
        append { id ->
            CompactionEntry(
                id = id,
                parentId = lastEntryId ?: currentStore.lastEntryId(),
                timestamp = clock.nowMillis(),
                summary = summary,
                firstKeptEntryId = firstKeptEntryId,
                tokensBefore = tokensBefore,
            )
        }
    }

    suspend fun alignTo(transcript: List<ChatMessage>): List<String?> {
        val currentStore = store ?: return List(transcript.size) { null }
        lastEntryId = currentStore.lastEntryId()
        val ids = projectedEntryIds(currentStore.entries())
        return when {
            ids.size == transcript.size -> ids
            ids.size > transcript.size -> ids.takeLast(transcript.size)
            else -> ids + List(transcript.size - ids.size) { null }
        }
    }

    fun reset() {
        lastEntryId = null
    }

    private suspend fun append(entryOf: suspend (String) -> SessionEntry): String? {
        val currentStore = store ?: return null
        return try {
            val id = currentStore.newEntryId()
            currentStore.append(entryOf(id))
            lastEntryId = id
            id
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            onFailure(error)
            null
        }
    }

    private fun projectedEntryIds(entries: List<SessionEntry>): List<String?> {
        val compactionIndex = entries.indexOfLast { it is CompactionEntry }
        if (compactionIndex < 0) return entries.filterIsInstance<MessageEntry>().map { it.id }
        val firstKept = (entries[compactionIndex] as? CompactionEntry)?.firstKeptEntryId
        val keptStart = firstKept?.let { first -> entries.indexOfFirst { it.id == first } }?.takeIf { it >= 0 }
        if (keptStart == null) return listOf<String?>(null) + entries.filterIsInstance<MessageEntry>().map { it.id }
        return listOf<String?>(null) + entries.drop(keptStart).filterIsInstance<MessageEntry>().map { it.id }
    }
}
