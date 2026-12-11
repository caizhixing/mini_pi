package com.mini.pi.device

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.ChatMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AgentServiceControllerLifecycleTest {
    @After
    fun resetTileRuntime() {
        TileRuntime.setRunning(false)
    }

    @Test
    fun existingSessionSkipsInitialize() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine(sessionId = "existing-session")
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()

        controller.sendTask("继续")
        advanceUntilIdle()

        assertEquals(listOf("newSession", "send"), engine.calls)
        assertEquals(1, callbacks.foregroundStarts)
        assertTrue(TileRuntime.running.value)
    }

    @Test
    fun budgetTickWithoutTripKeepsRunning() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()
        controller.sendTask("任务")
        advanceUntilIdle()

        controller.onBudgetTick()

        assertEquals(listOf("initialize", "newSession", "send"), engine.calls)
        assertTrue(callbacks.outcomes.isEmpty())
        assertTrue(TileRuntime.running.value)
    }

    @Test
    fun closeWhileIdle() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()

        controller.close()

        assertEquals(0, callbacks.foregroundStops)
        assertEquals(1, callbacks.idleCount)
        assertTrue(engine.calls.isEmpty())
        assertTrue(callbacks.outcomes.isEmpty())
    }

    @Test
    fun unhandledEventIgnored() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()
        controller.sendTask("任务")
        advanceUntilIdle()

        engine.emit(AgentEvent.MessageStart(ChatMessage.assistant("流式")))
        advanceUntilIdle()

        assertTrue(callbacks.outcomes.isEmpty())
        assertTrue(TileRuntime.running.value)
    }

    @Test
    fun stopDuringInitialize() = runTest(UnconfinedTestDispatcher()) {
        val gate = CompletableDeferred<Unit>()
        val engine = FakeChatEngine()
        engine.initializeGate = gate
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()

        controller.sendTask("任务")
        assertEquals(listOf("initialize"), engine.calls)

        controller.stopTask()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("initialize", "abort"), engine.calls)
        assertFalse(TileRuntime.running.value)
        assertEquals(TaskOutcomeKind.CANCELLED, callbacks.outcomes.singleOrNull()?.kind)
    }

    @Test
    fun stopDuringNewSession() = runTest(UnconfinedTestDispatcher()) {
        val gate = CompletableDeferred<Unit>()
        val engine = FakeChatEngine()
        engine.newSessionGate = gate
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()

        controller.sendTask("任务")
        assertEquals(listOf("initialize", "newSession"), engine.calls)

        controller.stopTask()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("initialize", "newSession", "abort"), engine.calls)
        assertFalse(TileRuntime.running.value)
        assertEquals(TaskOutcomeKind.CANCELLED, callbacks.outcomes.singleOrNull()?.kind)
    }
}
