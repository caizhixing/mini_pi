package com.mini.pi.device

import com.mini.pi.core.ToolCall
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import com.mini.pi.shared.device.CapabilityView
import com.mini.pi.shared.device.UiNode
import com.mini.pi.shared.device.UiTree
import com.mini.pi.shared.device.UiTreeSerializer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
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

    private fun waitTool(reader: UiTreeReader): UiWaitTool =
        UiWaitTool(reader, capabilities(), UiTreeSerializer())

    private fun capabilities(): CapabilityView = CapabilityView { capability ->
        CapabilityState(capability, CapabilityStatus.GRANTED, effective = true)
    }

    private companion object {
        const val CALL_ID = "call-1"
    }
}
