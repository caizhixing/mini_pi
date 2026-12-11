package com.mini.pi.core.tool

import com.mini.pi.core.support.TempWorkspace
import com.mini.pi.core.support.toolCall
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EditToolTest {
    private lateinit var temp: TempWorkspace
    private lateinit var tool: EditTool

    @Before
    fun setUp() {
        temp = TempWorkspace("pico-edit")
        tool = EditTool(temp.workspace)
    }

    @After
    fun tearDown() {
        temp.close()
    }

    @Test
    fun replacesUniqueMatch() = runBlocking {
        temp.root.resolve("unique.txt").writeText("hello world")

        val result = tool.executeValidated(toolCall("edit", """{"path":"unique.txt","oldText":"world","newText":"pico"}"""))

        assertFalse(result.isError)
        assertEquals("hello pico", temp.root.resolve("unique.txt").readText())
    }

    @Test
    fun zeroMatchesReportsCountZero() = runBlocking {
        temp.root.resolve("unique.txt").writeText("hello world")

        val result = tool.executeValidated(toolCall("edit", """{"path":"unique.txt","oldText":"nope","newText":"x"}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("未找到"))
        assertTrue(result.content.contains("匹配数 0"))
        assertEquals("hello world", temp.root.resolve("unique.txt").readText())
    }

    @Test
    fun multipleMatchesReportCountAndLeaveFileUnchanged() = runBlocking {
        temp.root.resolve("multi.txt").writeText("aaa")

        val result = tool.executeValidated(toolCall("edit", """{"path":"multi.txt","oldText":"a","newText":"b"}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("匹配数 3"))
        assertEquals("aaa", temp.root.resolve("multi.txt").readText())
    }

    @Test
    fun conflictOnStaleModifiedAtLeavesFileUnchanged() = runBlocking {
        temp.root.resolve("conflict.txt").writeText("hello world")
        val mtime = temp.workspace.stat("conflict.txt")?.modifiedAt ?: -1L

        val result = tool.executeValidated(
            toolCall("edit", """{"path":"conflict.txt","oldText":"world","newText":"pico","expectedModifiedAt":${mtime - 1000}}"""),
        )

        assertTrue(result.isError)
        assertTrue(result.content.contains("冲突"))
        assertEquals("hello world", temp.root.resolve("conflict.txt").readText())
    }

    @Test
    fun appliesWhenModifiedAtMatches() = runBlocking {
        temp.root.resolve("conflict.txt").writeText("hello world")
        val mtime = temp.workspace.stat("conflict.txt")?.modifiedAt ?: -1L

        val result = tool.executeValidated(
            toolCall("edit", """{"path":"conflict.txt","oldText":"world","newText":"pico","expectedModifiedAt":$mtime}"""),
        )

        assertFalse(result.isError)
        assertEquals("hello pico", temp.root.resolve("conflict.txt").readText())
    }

    @Test
    fun missingFileIsError() = runBlocking {
        val result = tool.executeValidated(toolCall("edit", """{"path":"missing.txt","oldText":"a","newText":"b"}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("文件不存在"))
    }

    @Test
    fun deniedPathIsError() = runBlocking {
        val result = tool.executeValidated(toolCall("edit", """{"path":"../escape.txt","oldText":"a","newText":"b"}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("拒绝"))
    }
}
