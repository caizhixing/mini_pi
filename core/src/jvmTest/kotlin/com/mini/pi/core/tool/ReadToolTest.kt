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

class ReadToolTest {
    private lateinit var temp: TempWorkspace
    private lateinit var tool: ReadTool

    @Before
    fun setUp() {
        temp = TempWorkspace("pico-read")
        tool = ReadTool(temp.workspace)
    }

    @After
    fun tearDown() {
        temp.close()
    }

    @Test
    fun readsAtMostTwoThousandLinesAndReportsRemaining() = runBlocking {
        temp.root.resolve("big.txt").writeText((1..2100).joinToString("\n") { "line $it" })

        val result = tool.executeValidated(toolCall("read", """{"path":"big.txt"}"""))

        assertFalse(result.isError)
        assertEquals("call-1", result.toolCallId)
        assertEquals("read", result.toolName)
        val body = result.content.substringBefore("\n\n[还有")
        assertEquals(2000, body.split('\n').size)
        assertTrue(body.endsWith("line 2000"))
        assertTrue(result.content.contains("还有 100 行未读取"))
    }

    @Test
    fun honorsOffsetAndLimit() = runBlocking {
        temp.root.resolve("ten.txt").writeText((1..10).joinToString("\n") { "line $it" })

        val result = tool.executeValidated(toolCall("read", """{"path":"ten.txt","offset":3,"limit":4}"""))

        assertFalse(result.isError)
        val body = result.content.substringBefore("\n\n[还有")
        assertEquals(listOf("line 3", "line 4", "line 5", "line 6"), body.split('\n'))
        assertTrue(result.content.contains("还有 4 行未读取"))
    }

    @Test
    fun readsFromOffsetToEndWhenLimitOmitted() = runBlocking {
        temp.root.resolve("ten.txt").writeText((1..10).joinToString("\n") { "line $it" })

        val result = tool.executeValidated(toolCall("read", """{"path":"ten.txt","offset":8}"""))

        assertFalse(result.isError)
        assertEquals(listOf("line 8", "line 9", "line 10"), result.content.split('\n'))
        assertFalse(result.content.contains("还有"))
    }

    @Test
    fun offsetBeyondFileEndIsError() = runBlocking {
        temp.root.resolve("ten.txt").writeText((1..10).joinToString("\n") { "line $it" })

        val result = tool.executeValidated(toolCall("read", """{"path":"ten.txt","offset":11}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("越界"))
    }

    @Test
    fun emptyFileWithOffsetBeyondStartIsError() = runBlocking {
        temp.root.resolve("empty.txt").writeText("")

        val result = tool.executeValidated(toolCall("read", """{"path":"empty.txt","offset":2}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("越界"))
    }

    @Test
    fun missingFileIsErrorWithReason() = runBlocking {
        val result = tool.executeValidated(toolCall("read", """{"path":"missing.txt"}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("不存在"))
    }

    @Test
    fun emptyFileReturnsEmptyContent() = runBlocking {
        temp.root.resolve("empty.txt").writeText("")

        val result = tool.executeValidated(toolCall("read", """{"path":"empty.txt"}"""))

        assertFalse(result.isError)
        assertEquals("", result.content)
    }

    @Test
    fun directoryReadIsError() = runBlocking {
        val result = tool.executeValidated(toolCall("read", """{"path":"."}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("不是文件"))
    }

    @Test
    fun deniedPathIsError() = runBlocking {
        val result = tool.executeValidated(toolCall("read", """{"path":"../escape.txt"}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("拒绝"))
    }
}
