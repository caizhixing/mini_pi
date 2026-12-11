package com.mini.pi.core.session

import com.mini.pi.core.Clock
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.MessageEntry
import com.mini.pi.core.PicoException
import com.mini.pi.core.SessionEntry
import com.mini.pi.core.SessionHeader
import com.mini.pi.core.SessionJson
import com.mini.pi.core.SessionStore
import com.mini.pi.core.SessionSummary
import com.mini.pi.core.SystemClock
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * JSONL 会话：append-only，一行一个条目，第一行是版本头。
 * 恢复时跳过损坏行并在 stderr 警告（PRD FR-S-1..5）。
 *
 * 文件路径：<sessionsDir>/<cwd-slug>/<timestamp>-<hash>.jsonl
 */
class JsonlSessionStore private constructor(
    private val file: File,
    override val sessionId: String,
    private val clock: Clock,
) : SessionStore {
    private val ioMutex = Mutex()
    private var cache: MutableList<SessionEntry>? = null
    private var entryCounter = 0

    override suspend fun append(entry: SessionEntry) {
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                ensureLoaded()
                file.appendText(SessionJson.json.encodeToString(SessionEntry.serializer(), entry) + "\n")
                cache?.add(entry)
            }
        }
    }

    override suspend fun entries(): List<SessionEntry> {
        ioMutex.withLock {
            withContext(Dispatchers.IO) { ensureLoaded() }
            return cache?.toList().orEmpty()
        }
    }

    override suspend fun lastEntryId(): String? = entries().lastOrNull()?.id

    override fun newEntryId(): String = "m${++entryCounter}-${SystemClock.nowMillis().toString(16)}"

    private suspend fun ensureLoaded() {
        if (cache != null) return
        cache = readEntries().toMutableList()
    }

    private fun readEntries(): List<SessionEntry> {
        if (!file.exists()) return emptyList()
        val entries = mutableListOf<SessionEntry>()
        file.forEachLine(Charsets.UTF_8) { line ->
            if (line.isBlank() || isSessionHeader(line)) return@forEachLine
            val parsed = runCatching { SessionJson.json.decodeFromString(MessageLineSerializer, line) }
            if (parsed.isSuccess) {
                entries += parsed.getOrThrow()
            } else {
                System.err.println("[session] 跳过损坏行：${line.take(80)}")
            }
        }
        return entries
    }

    private fun isSessionHeader(line: String): Boolean = runCatching {
        SessionJson.json.parseToJsonElement(line).jsonObject["type"]?.jsonPrimitive?.content
    }.getOrNull() == "session_header"

    companion object {
        private val MessageLineSerializer = SessionEntry.serializer()

        suspend fun create(
            sessionsDir: File,
            cwd: String,
            model: String,
            clock: Clock = SystemClock,
        ): JsonlSessionStore = withContext(Dispatchers.IO) {
            val directory = directoryFor(sessionsDir, cwd)
            if (!directory.exists() && !directory.mkdirs()) {
                throw PicoException(ErrorCategory.SESSION, "无法创建会话目录：${directory.absolutePath}")
            }
            val createdAt = clock.nowMillis()
            val stamp = isoFileStamp(createdAt)
            val hash = Integer.toHexString(cwd.hashCode()).takeLast(6).padStart(6, '0')
            val file = File(directory, "$stamp-$hash.jsonl")
            val id = file.nameWithoutExtension
            val header = SessionHeader(
                id = id,
                cwd = cwd,
                createdAt = createdAt,
                model = model,
                appVersion = "0.1.0",
            )
            file.writeText(SessionJson.json.encodeToString(SessionHeader.serializer(), header) + "\n", Charsets.UTF_8)
            JsonlSessionStore(file, id, clock)
        }

        suspend fun open(file: File, clock: Clock = SystemClock): JsonlSessionStore = withContext(Dispatchers.IO) {
            if (!file.exists()) throw PicoException(ErrorCategory.SESSION, "会话文件不存在：${file.absolutePath}")
            val header = readHeader(file)
                ?: throw PicoException(ErrorCategory.SESSION, "会话文件缺少版本头：${file.name}")
            if (header.version != 1) {
                throw PicoException(
                    ErrorCategory.SESSION,
                    "会话版本 ${header.version} 不受支持，当前只支持 version=1",
                )
            }
            JsonlSessionStore(file, header.id, clock)
        }

        suspend fun latest(sessionsDir: File): JsonlSessionStore? = withContext(Dispatchers.IO) {
            listFiles(sessionsDir).maxByOrNull { it.lastModified() }?.let { open(it) }
        }

        suspend fun list(sessionsDir: File): List<SessionSummary> = withContext(Dispatchers.IO) {
            listFiles(sessionsDir).mapNotNull { candidate ->
                runCatching {
                    val header = readHeader(candidate) ?: return@runCatching null
                    val entries = readFileEntries(candidate)
                    SessionSummary(
                        id = header.id,
                        filePath = candidate.absolutePath,
                        createdAt = header.createdAt,
                        model = header.model,
                        cwd = header.cwd,
                        messageCount = entries.size,
                        title = entries.firstOrNull()?.let { entry ->
                            (entry as? MessageEntry)?.message?.content?.lineSequence()?.firstOrNull()?.take(40)
                        }.orEmpty(),
                    )
                }.getOrNull()
            }.sortedByDescending { it.createdAt }
        }

        fun directoryFor(sessionsDir: File, cwd: String): File {
            val slug = cwd.trimEnd('/', '\\')
                .substringAfterLast('/', cwd.substringAfterLast('\\', "root"))
                .ifBlank { "root" }
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .take(32)
            val hash = Integer.toHexString(cwd.hashCode()).takeLast(6).padStart(6, '0')
            return File(sessionsDir, "$slug-$hash")
        }

        private fun listFiles(sessionsDir: File): List<File> {
            if (!sessionsDir.exists()) return emptyList()
            return sessionsDir.walkTopDown()
                .filter { it.isFile && it.name.endsWith(".jsonl") }
                .sortedByDescending { it.lastModified() }
                .toList()
        }

        private fun readHeader(file: File): SessionHeader? {
            val firstLine = runCatching { file.useLines { it.firstOrNull() } }.getOrNull() ?: return null
            return runCatching { SessionJson.json.decodeFromString(SessionHeader.serializer(), firstLine) }.getOrNull()
        }

        private fun readFileEntries(file: File): List<SessionEntry> {
            val entries = mutableListOf<SessionEntry>()
            runCatching {
                file.forEachLine(Charsets.UTF_8) { line ->
                    if (line.startsWith("{")) {
                        runCatching { SessionJson.json.decodeFromString(MessageLineSerializer, line) }
                            .onSuccess { entries += it }
                    }
                }
            }.onFailure { System.err.println("[session] 读取失败：${it.message}") }
            return entries
        }

        private fun isoFileStamp(millis: Long): String {
            val stamp = runCatching {
                SystemClock.javaClass.getDeclaredMethod("fileStamp").apply { isAccessible = true }
                    .invoke(SystemClock) as String
            }.getOrNull()
            if (stamp != null) return stamp
            val format = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH-mm-ss", java.util.Locale.US)
            return format.format(java.util.Date(millis))
        }
    }
}
