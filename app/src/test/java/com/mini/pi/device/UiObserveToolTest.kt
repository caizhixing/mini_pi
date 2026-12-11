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
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNotNull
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
    fun invalidArguments() = runTest {
        val reader = UiTreeReader { throw AssertionError("参数非法时不得读树") }
        val result = observe(reader, capabilities(CapabilityStatus.GRANTED))
            .execute(ToolCall(CALL_ID, "ui_observe", """{"unexpected":true}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("INVALID_ARGUMENT"))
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

    @Test
    fun serializeRunsOffCallingThread() = runTest {
        val callingThread = Thread.currentThread()
        val readThread = AtomicReference<Thread?>(null)
        val serializeThread = AtomicReference<Thread?>(null)
        val nodes = ThreadRecordingList(listOf(UiNode(text = "hello"))) { serializeThread.set(it) }
        val reader = UiTreeReader {
            readThread.set(Thread.currentThread())
            UiTree(nodes = nodes)
        }

        val result = observe(reader, capabilities(CapabilityStatus.GRANTED), Dispatchers.IO)
            .execute(ToolCall(CALL_ID, "ui_observe", "{}"))

        assertFalse(result.isError)
        assertNotNull(serializeThread.get())
        assertNotSame(callingThread, readThread.get())
        assertNotSame(callingThread, serializeThread.get())
    }

    private fun observe(
        reader: UiTreeReader,
        capabilities: CapabilityView,
        treeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    ): UiObserveTool =
        UiObserveTool(reader, capabilities, UiTreeSerializer(), treeDispatcher = treeDispatcher)

    private fun capabilities(status: CapabilityStatus): CapabilityView = CapabilityView { capability ->
        CapabilityState(capability, status, effective = status == CapabilityStatus.GRANTED)
    }

    private companion object {
        const val CALL_ID = "call-1"
    }
}

private class ThreadRecordingList<T>(
    private val delegate: List<T>,
    private val onIterate: (Thread) -> Unit,
) : List<T> by delegate {
    override fun iterator(): Iterator<T> {
        onIterate(Thread.currentThread())
        return delegate.iterator()
    }
}
