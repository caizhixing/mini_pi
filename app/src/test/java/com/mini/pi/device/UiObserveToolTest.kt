package com.mini.pi.device

import com.mini.pi.core.ToolCall
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import com.mini.pi.shared.device.CapabilityView
import com.mini.pi.shared.device.UiTree
import com.mini.pi.shared.device.UiTreeSerializer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiObserveToolTest {
    @Test
    fun noRoot() = runTest {
        val result = observe(UiTreeReader { null }, capabilities(CapabilityStatus.GRANTED))
            .execute(ToolCall(CALL_ID, "ui_observe", "{}"))

        assertTrue(result.isError)
        assertTrue(result.content.contains("NO_ACCESSIBLE_NODES"))
    }

    @Test
    fun missingCapability() = runTest {
        val reader = UiTreeReader { throw AssertionError("缺能力时不得读树") }
        val result = observe(reader, capabilities(CapabilityStatus.MISSING))
            .execute(ToolCall(CALL_ID, "ui_observe", "{}"))

        assertTrue(result.isError)
        assertTrue(result.content.contains("NEEDS_PERMISSION"))
        assertTrue(result.content.contains(Capability.ACCESSIBILITY_OBSERVE.name))
    }

    @Test
    fun serializesTree() = runTest {
        val tree = UiTree(app = "com.example.app", screen = "Main", nodes = listOf())
        val result = observe(UiTreeReader { tree }, capabilities(CapabilityStatus.GRANTED))
            .execute(ToolCall(CALL_ID, "ui_observe", "{}"))

        assertFalse(result.isError)
        assertTrue(result.content.contains("\"nodes\":["))
        assertTrue(result.content.contains("\"truncated\":false"))
    }

    private fun observe(reader: UiTreeReader, capabilities: CapabilityView): UiObserveTool =
        UiObserveTool(reader, capabilities, UiTreeSerializer())

    private fun capabilities(status: CapabilityStatus): CapabilityView = CapabilityView { capability ->
        CapabilityState(capability, status, effective = status == CapabilityStatus.GRANTED)
    }

    private companion object {
        const val CALL_ID = "call-1"
    }
}
