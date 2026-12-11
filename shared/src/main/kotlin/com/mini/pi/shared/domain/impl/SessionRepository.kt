package com.mini.pi.shared.domain.impl

import com.mini.pi.core.ChatMessage
import com.mini.pi.core.Clock
import com.mini.pi.core.PicoException
import com.mini.pi.core.SessionProjection
import com.mini.pi.core.SessionStore
import com.mini.pi.core.SessionSummary
import com.mini.pi.core.session.JsonlSessionStore
import java.io.File
import java.io.IOException

/**
 * 会话文件的全部读写入口。上层只依赖 [SessionStore] 抽象，不直接碰 JSONL 细节。
 */
internal class SessionRepository(
    private val sessionsDir: File,
    private val cwd: String,
    private val clock: Clock,
) {
    suspend fun create(model: String): SessionStore =
        JsonlSessionStore.create(sessionsDir, cwd, model, clock)

    suspend fun list(): List<SessionSummary> = try {
        JsonlSessionStore.list(sessionsDir)
    } catch (error: IOException) {
        System.err.println("[session] 列表读取失败：${error.message}")
        emptyList()
    }

    suspend fun latest(): SessionStore? {
        val summary = list().maxByOrNull { it.createdAt } ?: return null
        return openFile(File(summary.filePath))
    }

    suspend fun open(sessionId: String): SessionStore? {
        val summary = list().firstOrNull { it.id == sessionId } ?: return null
        return openFile(File(summary.filePath))
    }

    suspend fun messages(store: SessionStore): List<ChatMessage> =
        SessionProjection.project(store.entries())

    private suspend fun openFile(file: File): SessionStore? = try {
        JsonlSessionStore.open(file, clock)
    } catch (error: PicoException) {
        System.err.println("[session] 打开失败：${error.message}")
        null
    }
}
