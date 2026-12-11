package com.mini.pi.core.tool

import com.mini.pi.core.support.TempWorkspace
import com.mini.pi.core.support.toolCall
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WriteToolTest {
    private lateinit var temp: TempWorkspace
    private lateinit var tool: WriteTool

    @Before
    fun setUp() {
        temp = TempWorkspace("pico-write")
        tool = WriteTool(temp.workspace)
    }

    @After
    fun tearDown() {
        temp.close()
    }

    @Test
    fun overwritesExistingFileContent() = runBlocking {
        temp.root.resolve("file.txt").writeText("old content")

        val result = tool.executeValidated(toolCall("write", """{"path":"file.txt","content":"new content"}"""))

        assertFalse(result.isError)
        assertEquals("new content", temp.root.resolve("file.txt").readText())
    }

    @Test
    fun createsMissingParentDirectories() = runBlocking {
        val result = tool.executeValidated(toolCall("write", """{"path":"deep/nested/dir/file.txt","content":"hello"}"""))

        assertFalse(result.isError)
        assertEquals("hello", temp.root.resolve("deep/nested/dir/file.txt").readText())
    }

    @Test
    fun statsReflectSizeAndModifiedAtAfterWrite() = runBlocking {
        val content = "hello pico"

        val result = tool.executeValidated(toolCall("write", """{"path":"stats.txt","content":"$content"}"""))

        assertFalse(result.isError)
        val entry = temp.workspace.stat("stats.txt")
        assertNotNull(entry)
        assertEquals(content.encodeToByteArray().size.toLong(), entry?.sizeBytes ?: -1L)
        assertTrue((entry?.modifiedAt ?: 0L) > 0L)
    }

    @Test
    fun deniedPathIsErrorAndWritesNothing() = runBlocking {
        val escapedName = "pico-escape-${System.nanoTime()}.txt"
        val escaped = File(temp.root.parentFile, escapedName)

        val result = tool.executeValidated(toolCall("write", """{"path":"../$escapedName","content":"x"}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("拒绝"))
        assertFalse(escaped.exists())
    }

    @Test
    fun writingToDirectoryIsError() = runBlocking {
        val result = tool.executeValidated(toolCall("write", """{"path":".","content":"x"}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("执行失败"))
    }
}
