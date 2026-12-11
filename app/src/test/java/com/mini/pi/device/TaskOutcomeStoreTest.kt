package com.mini.pi.device

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TaskOutcomeStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun noAutoResume() {
        val file = File(tempFolder.root, "task_outcome.tsv")
        val store = TaskOutcomeStore(file)
        assertNull(store.load())

        store.save(TaskOutcome(TaskOutcomeKind.SUCCESS, "第一次", 100L))
        store.save(TaskOutcome(TaskOutcomeKind.FAILURE, "第二行\n带\t制表", 200L))

        val latest = store.load()
        assertNotNull(latest)
        if (latest != null) {
            assertEquals(TaskOutcomeKind.FAILURE, latest.kind)
            assertEquals(200L, latest.finishedAtMillis)
            assertEquals("第二行\n带\t制表", latest.summary)
        }
        assertEquals(1, file.readLines().size)

        assertFalse(
            TaskOutcomeStore::class.java.declaredMethods.any { it.name.contains("resume", true) },
        )
        val serviceSource = File("src/main/java/com/mini/pi/device/AgentService.kt").readText()
        assertFalse(serviceSource.contains("startService"))
        assertFalse(serviceSource.contains("autoResume"))
    }

    @Test
    fun malformedRecordIsIgnored() {
        val file = File(tempFolder.root, "task_outcome.tsv")
        file.writeText("not-an-outcome")

        assertNull(TaskOutcomeStore(file).load())
    }

    @Test
    fun invalidRecordsIgnored() {
        val file = File(tempFolder.root, "task_outcome.tsv")
        val store = TaskOutcomeStore(file)

        file.writeText("")
        assertNull(store.load())

        file.writeText("UNKNOWN\t100\tx")
        assertNull(store.load())

        file.writeText("SUCCESS\tnot-a-number\tx")
        assertNull(store.load())

        file.writeText("SUCCESS\t100")
        assertNull(store.load())

        file.writeText("SUCCESS\t100\tfoo\\qbar")
        val parsed = store.load()
        assertNotNull(parsed)
        if (parsed != null) assertEquals("fooqbar", parsed.summary)

        file.writeText("SUCCESS\t100\tfoo\\rbar\\")
        val escaped = store.load()
        assertNotNull(escaped)
        if (escaped != null) assertEquals("foo\rbar\\", escaped.summary)
    }

    @Test
    fun saveCreatesParentsAndSwallowsFailure() {
        val nested = File(tempFolder.root, "nested/dir/task_outcome.tsv")
        val store = TaskOutcomeStore(nested)
        store.save(TaskOutcome(TaskOutcomeKind.CANCELLED, "取消", 300L))

        assertEquals(TaskOutcomeKind.CANCELLED, store.load()?.kind)

        val directory = File(tempFolder.root, "outcome-dir")
        assertTrue(directory.mkdirs())
        TaskOutcomeStore(directory).save(TaskOutcome(TaskOutcomeKind.SUCCESS, "x", 1L))

        assertNull(TaskOutcomeStore(directory).load())
    }
}
