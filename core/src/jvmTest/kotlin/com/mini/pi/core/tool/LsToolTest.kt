package com.mini.pi.core.tool

import com.mini.pi.core.support.TempWorkspace
import com.mini.pi.core.support.toolCall
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LsToolTest {
    private lateinit var temp: TempWorkspace
    private lateinit var tool: LsTool

    @Before
    fun setUp() {
        temp = TempWorkspace("pico-ls")
        tool = LsTool(temp.workspace)
    }

    @After
    fun tearDown() {
        temp.close()
    }

    @Test
    fun listsFilesAndDirectories() = runBlocking {
        temp.root.resolve("a.txt").writeText("abc")
        temp.root.resolve("sub").mkdir()

        val result = tool.executeValidated(toolCall("ls", """{"path":"."}"""))

        assertFalse(result.isError)
        assertTrue(result.content.contains("文件\ta.txt\t3 字节"))
        assertTrue(result.content.contains("目录\tsub\t0 字节"))
        assertTrue(result.content.contains("mtime="))
    }

    @Test
    fun emptyDirectoryHasExplicitMessage() = runBlocking {
        temp.root.resolve("empty").mkdir()

        val result = tool.executeValidated(toolCall("ls", """{"path":"empty"}"""))

        assertFalse(result.isError)
        assertTrue(result.content.contains("目录为空"))
    }

    @Test
    fun missingDirectoryIsError() = runBlocking {
        val result = tool.executeValidated(toolCall("ls", """{"path":"missing"}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("不存在"))
    }

    @Test
    fun filesystemFileIsError() = runBlocking {
        temp.root.resolve("a.txt").writeText("abc")

        val result = tool.executeValidated(toolCall("ls", """{"path":"a.txt"}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("不是目录"))
    }

    @Test
    fun deniedPathIsError() = runBlocking {
        val result = tool.executeValidated(toolCall("ls", """{"path":"../escape"}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("拒绝"))
    }

    @Test
    fun defaultsToWorkspaceRoot() = runBlocking {
        temp.root.resolve("a.txt").writeText("abc")

        val result = tool.executeValidated(toolCall("ls", "{}"))

        assertFalse(result.isError)
        assertTrue(result.content.contains("a.txt"))
    }
}
