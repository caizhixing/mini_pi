package com.mini.pi.core.session

import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.MessageEntry
import com.mini.pi.core.PicoException
import com.mini.pi.core.SessionEntry
import com.mini.pi.core.SessionHeader
import com.mini.pi.core.SessionJson
import com.mini.pi.core.SessionSummary
import com.mini.pi.core.support.FakeClock
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class JsonlSessionStoreTest {
    private lateinit var sessionsDir: File
    private val clock = FakeClock()
    private val cwd = "workspace/my-app"

    @Before
    fun setUp() {
        sessionsDir = Files.createTempDirectory("jsonl-session-test").toFile()
    }

    @After
    fun tearDown() {
        sessionsDir.deleteRecursively()
    }

    private fun headerLine(
        id: String,
        version: Int = 1,
        createdAt: Long = 1L,
    ): String = SessionJson.json.encodeToString(
        SessionHeader.serializer(),
        SessionHeader(version = version, id = id, cwd = cwd, createdAt = createdAt, model = "deepseek-chat"),
    )

    private fun messageLine(id: String, content: String, parentId: String? = null): String =
        SessionJson.json.encodeToString(
            SessionEntry.serializer(),
            MessageEntry(id = id, parentId = parentId, timestamp = 1L, message = ChatMessage.user(content)),
        )

    private fun writeSession(relativeDirectory: String, fileName: String, lines: List<String>): File {
        val directory = File(sessionsDir, relativeDirectory).apply { mkdirs() }
        return File(directory, fileName).apply { writeText(lines.joinToString("\n") + "\n") }
    }

    private fun sessionFile(store: JsonlSessionStore): File =
        File(JsonlSessionStore.directoryFor(sessionsDir, cwd), "${store.sessionId}.jsonl")

    @Test
    fun `create 写入版本头并生成 slug 目录与时间戳文件名`() = runTest {
        val store = JsonlSessionStore.create(sessionsDir, cwd, "deepseek-chat", clock)

        val directory = JsonlSessionStore.directoryFor(sessionsDir, cwd)
        assertTrue(directory.isDirectory)
        assertTrue(directory.name.startsWith("my-app-"))

        val file = sessionFile(store)
        assertTrue(file.isFile)
        assertTrue(Regex("""\d{4}-\d{2}-\d{2}T\d{2}-\d{2}-\d{2}-[0-9a-f]{6}\.jsonl""").matches(file.name))
        assertEquals(store.sessionId, file.nameWithoutExtension)

        val firstLine = file.readLines().single()
        assertTrue(firstLine.startsWith("""{"type":"session_header","version":1"""))
        val header = SessionJson.json.decodeFromString(SessionHeader.serializer(), firstLine)
        assertEquals(cwd, header.cwd)
        assertEquals("deepseek-chat", header.model)
        assertEquals(store.sessionId, header.id)
        assertEquals(clock.nowMillis(), header.createdAt)
    }

    @Test
    fun `append 追加到文件并可被 open 读回`() = runTest {
        val store = JsonlSessionStore.create(sessionsDir, cwd, "deepseek-chat", clock)
        val file = sessionFile(store)

        store.append(MessageEntry("m1", null, 1L, ChatMessage.user("你好")))
        assertEquals(2, file.readLines().size)

        store.append(MessageEntry("m2", "m1", 2L, ChatMessage.assistant("收到")))
        assertEquals(3, file.readLines().size)

        val reopened = JsonlSessionStore.open(file, clock)
        val entries = reopened.entries()
        assertEquals(listOf("m1", "m2"), entries.map { it.id })
        assertEquals("你好", (entries.first() as MessageEntry).message.content)
        assertEquals("m2", reopened.lastEntryId())
        assertTrue(reopened.newEntryId().startsWith("m"))
    }

    @Test
    fun `open 不存在的文件抛出 SESSION 异常`() = runTest {
        val missing = File(sessionsDir, "missing.jsonl")

        var failure: PicoException? = null
        try {
            JsonlSessionStore.open(missing, clock)
        } catch (error: PicoException) {
            failure = error
        }

        assertEquals(ErrorCategory.SESSION, failure?.category)
        assertTrue(failure?.message.orEmpty().contains("不存在"))
        assertTrue(failure?.message.orEmpty().contains("missing.jsonl"))
    }

    @Test
    fun `缺少版本头时拒绝加载`() = runTest {
        val file = writeSession("broken", "no-header.jsonl", listOf(messageLine("m1", "没有版本头")))

        var failure: PicoException? = null
        try {
            JsonlSessionStore.open(file, clock)
        } catch (error: PicoException) {
            failure = error
        }

        assertEquals(ErrorCategory.SESSION, failure?.category)
        assertTrue(failure?.message.orEmpty().contains("版本头"))
    }

    @Test
    fun `header 版本不支持时拒绝加载并提示当前版本`() = runTest {
        val file = writeSession("legacy", "v2.jsonl", listOf(headerLine("v2", version = 2)))

        var failure: PicoException? = null
        try {
            JsonlSessionStore.open(file, clock)
        } catch (error: PicoException) {
            failure = error
        }

        assertEquals(ErrorCategory.SESSION, failure?.category)
        assertTrue(failure?.message.orEmpty().contains("2"))
        assertTrue(failure?.message.orEmpty().contains("version=1"))
    }

    @Test
    fun `损坏行与半截行被跳过且不影响其他条目`() = runTest {
        val truncated =
            "{\"type\":\"message\",\"id\":\"m2\",\"parentId\":\"m1\",\"timestamp\":2,\"message\":{\"role\":\"user\""
        val file = File(sessionsDir, "broken.jsonl")
        file.writeText(
            headerLine("broken") + "\n" +
                messageLine("m1", "有效") + "\n" +
                "{这不是 JSON}\n" +
                truncated,
        )

        val store = JsonlSessionStore.open(file, clock)

        assertEquals(listOf("m1"), store.entries().map { it.id })
        assertEquals("m1", store.lastEntryId())
        assertEquals(4, file.readLines().size)
    }

    @Test
    fun `latest 返回最后修改的会话文件`() = runTest {
        val older = writeSession("a", "older.jsonl", listOf(headerLine("older", createdAt = 100L)))
        val newer = writeSession("b", "newer.jsonl", listOf(headerLine("newer", createdAt = 200L)))
        assertTrue(older.setLastModified(1_000_000L))
        assertTrue(newer.setLastModified(2_000_000L))

        assertEquals("newer", JsonlSessionStore.latest(sessionsDir)?.sessionId)
        assertNull(JsonlSessionStore.latest(File(sessionsDir, "missing")))
    }

    @Test
    fun `list 按创建时间倒序且统计消息数与标题`() = runTest {
        writeSession(
            "a",
            "older.jsonl",
            listOf(
                headerLine("older", createdAt = 100L),
                messageLine("o1", "第一行标题\n第二行"),
                messageLine("o2", "第二条", "o1"),
            ),
        )
        writeSession(
            "b",
            "newer.jsonl",
            listOf(
                headerLine("newer", createdAt = 200L),
                messageLine("n1", "新会话标题"),
            ),
        )

        val summaries: List<SessionSummary> = JsonlSessionStore.list(sessionsDir)

        assertEquals(listOf("newer", "older"), summaries.map { it.id })
        assertEquals(1, summaries[0].messageCount)
        assertEquals(2, summaries[1].messageCount)
        assertEquals("新会话标题", summaries[0].title)
        assertEquals("第一行标题", summaries[1].title)
        assertEquals(cwd, summaries[0].cwd)
        assertEquals("deepseek-chat", summaries[0].model)
        assertTrue(File(summaries[0].filePath).isFile)
        assertTrue(JsonlSessionStore.list(File(sessionsDir, "missing")).isEmpty())
    }
}
