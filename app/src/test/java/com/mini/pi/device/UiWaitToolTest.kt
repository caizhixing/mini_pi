package com.mini.pi.device

import com.mini.pi.core.ToolCall
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import com.mini.pi.shared.device.CapabilityView
import com.mini.pi.shared.device.UiNode
import com.mini.pi.shared.device.UiTree
import com.mini.pi.shared.device.UiTreeSerializer
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UiWaitToolTest {
    @Test
    fun timeout() = runTest {
        val result = waitTool(UiTreeReader { null })
            .execute(ToolCall(CALL_ID, "ui_wait", """{"textContains":"never","timeoutMs":800}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("TIMEOUT"))
        assertTrue(testScheduler.currentTime <= 800L)
    }

    @Test
    fun returnsTreeWhenTextMatches() = runTest {
        val tree = UiTree(
            app = "com.example.app",
            nodes = listOf(UiNode(text = "Loading finished")),
        )
        val result = waitTool(UiTreeReader { tree })
            .execute(ToolCall(CALL_ID, "ui_wait", """{"textContains":"loading","timeoutMs":5000}"""))

        assertFalse(result.isError)
        assertTrue(result.content.contains("\"truncated\":false"))
        assertTrue(testScheduler.currentTime <= 5000L)
    }

    @Test
    fun matchesPackageIs() = runTest {
        val tree = UiTree(app = "com.example.app", nodes = listOf(UiNode(text = "unrelated")))
        val result = waitTool(UiTreeReader { tree })
            .execute(ToolCall(CALL_ID, "ui_wait", """{"packageIs":"com.example.app","timeoutMs":1000}"""))

        assertFalse(result.isError)
        assertTrue(result.content.contains("\"app\":\"com.example.app\""))
    }

    @Test
    fun rejectsInvalidTimeout() = runTest {
        val reader = UiTreeReader { throw AssertionError("非法 timeout 不得开始轮询") }
        listOf("0", "-5", "30001").forEach { timeout ->
            val result = waitTool(reader)
                .execute(ToolCall(CALL_ID, "ui_wait", """{"textContains":"x","timeoutMs":$timeout}"""))

            assertTrue(result.isError)
            assertTrue(result.content.contains("INVALID_ARGUMENT"))
        }
    }

    @Test
    fun pollsUntilConditionMatches() = runTest {
        var reads = 0
        val reader = UiTreeReader {
            reads += 1
            val text = if (reads == 1) "Loading" else "Done"
            UiTree(nodes = listOf(UiNode(text = text)))
        }
        val result = waitTool(reader)
            .execute(ToolCall(CALL_ID, "ui_wait", """{"textContains":"done","timeoutMs":1000}"""))

        assertFalse(result.isError)
        assertTrue(reads >= 2)
        assertTrue(testScheduler.currentTime >= 250L)
    }

    @Test
    fun doesNotMatchPasswordText() = runTest {
        val tree = UiTree(
            nodes = listOf(
                UiNode(text = "hunter2", desc = "hunter2", password = true),
                UiNode(text = "Loading"),
            ),
        )
        val result = waitTool(UiTreeReader { tree })
            .execute(ToolCall(CALL_ID, "ui_wait", """{"textContains":"hunt","timeoutMs":300}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("TIMEOUT"))
    }

    @Test
    fun waitRunsOffCallingThread() = runBlocking {
        val callingThread = Thread.currentThread()
        val readerThread = AtomicReference<Thread?>(null)
        val reader = UiTreeReader {
            readerThread.set(Thread.currentThread())
            UiTree(nodes = listOf(UiNode(text = "done")))
        }

        val tool = UiWaitTool(
            reader = reader,
            capabilities = capabilities(),
            serializer = UiTreeSerializer(),
            treeDispatcher = Dispatchers.IO,
        )
        val result = tool.execute(ToolCall(CALL_ID, "ui_wait", """{"textContains":"done","timeoutMs":1000}"""))

        assertFalse(result.isError)
        assertNotNull(readerThread.get())
        assertNotSame(callingThread, readerThread.get())
    }

    @Test
    fun matchesOrdinaryChildOfPasswordNode() = runTest {
        val tree = UiTree(
            nodes = listOf(
                UiNode(
                    text = "hunter2",
                    password = true,
                    children = listOf(UiNode(text = "visible target")),
                ),
            ),
        )
        val result = waitTool(UiTreeReader { tree })
            .execute(ToolCall(CALL_ID, "ui_wait", """{"textContains":"target","timeoutMs":1000}"""))

        assertFalse(result.isError)
        assertTrue(result.content.contains("\"visible target\""))
    }

    private fun TestScope.waitTool(
        reader: UiTreeReader,
        treeDispatcher: CoroutineDispatcher = StandardTestDispatcher(testScheduler),
    ): UiWaitTool = UiWaitTool(
        reader = reader,
        capabilities = capabilities(),
        serializer = UiTreeSerializer(),
        treeDispatcher = treeDispatcher,
    )

    private fun capabilities(): CapabilityView = CapabilityView { capability ->
        CapabilityState(capability, CapabilityStatus.GRANTED, effective = true)
    }

    private companion object {
        const val CALL_ID = "call-1"
    }
}
