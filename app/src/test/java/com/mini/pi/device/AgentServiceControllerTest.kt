package com.mini.pi.device

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.StopReason
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AgentServiceControllerTest {
    @After
    fun resetTileRuntime() {
        TileRuntime.setRunning(false)
    }

    @Test
    fun startTask() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.start()
        controller.onServiceCreated()

        controller.sendTask("  整理通知  ")
        advanceUntilIdle()

        assertEquals(listOf("initialize", "newSession", "send"), engine.calls)
        assertEquals(listOf("整理通知"), engine.texts)
        assertEquals(1, callbacks.foregroundStarts)
        assertEquals(1, callbacks.idleCount)
        assertTrue(TileRuntime.running.value)

        engine.emit(AgentEvent.AgentEnd(listOf(ChatMessage.assistant("已完成"))))
        advanceUntilIdle()

        assertFalse(TileRuntime.running.value)
        assertEquals(1, callbacks.foregroundStops)
        assertEquals(2, callbacks.idleCount)
        assertEquals(1, callbacks.stopServiceCount)
        assertEquals(1, callbacks.outcomes.size)
        val outcome = callbacks.outcomes.singleOrNull()
        assertNotNull(outcome)
        if (outcome != null) {
            assertEquals(TaskOutcomeKind.SUCCESS, outcome.kind)
            assertEquals("已完成", outcome.summary)
        }
    }

    @Test
    fun steerWhileRunning() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()
        controller.sendTask("第一段")
        advanceUntilIdle()

        controller.sendTask("补充要求")

        assertEquals(listOf("initialize", "newSession", "send", "steer"), engine.calls)
        assertEquals(listOf("第一段", "补充要求"), engine.texts)
        assertEquals(1, callbacks.foregroundStarts)
        assertTrue(TileRuntime.running.value)
        assertTrue(callbacks.outcomes.isEmpty())
    }

    @Test
    fun stop() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()
        controller.sendTask("执行中")
        advanceUntilIdle()

        controller.stopTask()

        assertEquals(listOf("initialize", "newSession", "send", "abort"), engine.calls)
        assertFalse(TileRuntime.running.value)
        assertEquals(1, callbacks.foregroundStops)
        assertEquals(2, callbacks.idleCount)
        assertEquals(1, callbacks.stopServiceCount)
        assertTrue(callbacks.errors.isEmpty())
        val outcome = callbacks.outcomes.singleOrNull()
        assertNotNull(outcome)
        if (outcome != null) {
            assertEquals(TaskOutcomeKind.CANCELLED, outcome.kind)
            assertEquals("任务已停止", outcome.summary)
        }

        engine.emit(AgentEvent.Failure(ErrorCategory.USER, "已中断"))
        engine.emit(AgentEvent.AgentEnd(emptyList()))
        advanceUntilIdle()

        assertEquals(1, callbacks.outcomes.size)
        assertEquals(listOf("initialize", "newSession", "send", "abort"), engine.calls)
    }

    @Test
    fun blankTaskIgnored() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()

        controller.sendTask("   ")

        assertTrue(engine.calls.isEmpty())
        assertFalse(TileRuntime.running.value)
        assertEquals(1, callbacks.blankIgnoredCount)
        assertEquals(1, callbacks.idleCount)
        assertEquals(1, callbacks.stopServiceCount)
    }

    @Test
    fun gateBlocksStart() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val needed = CapabilityState(
            capability = Capability.POST_NOTIFICATIONS,
            status = CapabilityStatus.MISSING,
            effective = false,
            detail = "notification permission required before task start",
        )
        val controller = newController(
            engine = engine,
            callbacks = callbacks,
            scope = backgroundScope,
            gate = { TaskStartDecision.Needs(needed) },
        )
        controller.start()
        controller.onServiceCreated()

        controller.sendTask("任务")
        advanceUntilIdle()

        assertTrue(engine.calls.isEmpty())
        assertFalse(TileRuntime.running.value)
        assertEquals(0, callbacks.foregroundStarts)
        assertEquals(1, callbacks.taskBlockedCount)
        assertEquals(listOf(needed), callbacks.blockedStates)
        assertEquals(2, callbacks.idleCount)
        assertEquals(1, callbacks.stopServiceCount)
        assertTrue(callbacks.outcomes.isEmpty())
    }

    @Test
    fun unconfiguredEngineReportsFailure() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine(initializeResult = false)
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()

        controller.sendTask("任务")
        advanceUntilIdle()

        assertEquals(listOf("initialize"), engine.calls)
        assertTrue(engine.texts.isEmpty())
        assertFalse(TileRuntime.running.value)
        assertEquals(1, callbacks.foregroundStarts)
        assertEquals(1, callbacks.foregroundStops)
        assertEquals(2, callbacks.idleCount)
        assertEquals(1, callbacks.errors.size)
        val outcome = callbacks.outcomes.singleOrNull()
        assertNotNull(outcome)
        if (outcome != null) {
            assertEquals(TaskOutcomeKind.FAILURE, outcome.kind)
            assertEquals("任务未启动：请先在设置中填写 API Key", outcome.summary)
        }
    }

    @Test
    fun failedTurnKeepsSingleFailureOutcome() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()
        controller.sendTask("任务")
        advanceUntilIdle()

        engine.emit(AgentEvent.Failure(ErrorCategory.MODEL, "模型不可用"))
        engine.emit(AgentEvent.AgentEnd(emptyList()))
        advanceUntilIdle()

        assertEquals(1, callbacks.outcomes.size)
        assertEquals(1, callbacks.errors.size)
        assertEquals("模型不可用", callbacks.errors.single())
        val outcome = callbacks.outcomes.singleOrNull()
        assertNotNull(outcome)
        if (outcome != null) assertEquals(TaskOutcomeKind.FAILURE, outcome.kind)
    }

    @Test
    fun sessionFailureDoesNotEndTask() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()
        controller.sendTask("任务")
        advanceUntilIdle()

        engine.emit(AgentEvent.Failure(ErrorCategory.SESSION, "会话恢复失败"))
        advanceUntilIdle()

        assertTrue(callbacks.outcomes.isEmpty())
        assertTrue(TileRuntime.running.value)

        controller.stopTask()
        assertEquals(listOf("initialize", "newSession", "send", "abort"), engine.calls)
    }

    @Test
    fun stopWhileIdle() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.start()
        controller.onServiceCreated()
        controller.onBudgetTick()

        controller.stopTask()

        assertTrue(engine.calls.isEmpty())
        assertFalse(TileRuntime.running.value)
        assertEquals(0, callbacks.foregroundStarts)
        assertEquals(2, callbacks.idleCount)
        assertEquals(1, callbacks.stopServiceCount)
        assertTrue(callbacks.outcomes.isEmpty())
    }

    @Test
    fun blankWhileRunningKeepsTask() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()
        controller.sendTask("第一段")
        advanceUntilIdle()

        controller.sendTask("  ")

        assertEquals(1, callbacks.blankIgnoredCount)
        assertEquals(0, callbacks.stopServiceCount)
        assertTrue(callbacks.outcomes.isEmpty())
        assertTrue(TileRuntime.running.value)
        assertEquals(listOf("initialize", "newSession", "send"), engine.calls)

        engine.emit(AgentEvent.AgentEnd(listOf(ChatMessage.assistant("完成"))))
        advanceUntilIdle()

        assertEquals(1, callbacks.stopServiceCount)
        assertEquals(TaskOutcomeKind.SUCCESS, callbacks.outcomes.singleOrNull()?.kind)
    }

    @Test
    fun closeWhileRunning() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()
        controller.sendTask("执行中")
        advanceUntilIdle()

        controller.close()

        assertEquals(listOf("initialize", "newSession", "send", "abort"), engine.calls)
        assertFalse(TileRuntime.running.value)
        assertEquals(1, callbacks.foregroundStops)
        assertEquals(1, callbacks.idleCount)
        assertTrue(callbacks.outcomes.isEmpty())
    }

    @Test
    fun startFailureReportsFailure() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        engine.sendFailure = IllegalStateException("boom")
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()

        controller.sendTask("任务")
        advanceUntilIdle()

        assertEquals(listOf("initialize", "newSession", "send"), engine.calls)
        assertFalse(TileRuntime.running.value)
        assertEquals(1, callbacks.foregroundStops)
        assertEquals(2, callbacks.idleCount)
        assertEquals(1, callbacks.errors.size)
        assertEquals("任务启动失败：boom", callbacks.errors.single())
        val outcome = callbacks.outcomes.singleOrNull()
        assertNotNull(outcome)
        if (outcome != null) {
            assertEquals(TaskOutcomeKind.FAILURE, outcome.kind)
            assertEquals("任务启动失败：boom", outcome.summary)
        }
    }

    @Test
    fun errorStopReasonIsFailure() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()
        controller.sendTask("任务")
        advanceUntilIdle()

        engine.emit(
            AgentEvent.AgentEnd(
                listOf(ChatMessage.assistant("模型报错", stopReason = StopReason.ERROR)),
            ),
        )
        advanceUntilIdle()

        val outcome = callbacks.outcomes.singleOrNull()
        assertNotNull(outcome)
        if (outcome != null) {
            assertEquals(TaskOutcomeKind.FAILURE, outcome.kind)
            assertEquals("模型报错", outcome.summary)
        }
        assertEquals(1, callbacks.errors.size)
    }

    @Test
    fun summaryFallbackAndTruncation() = runTest(UnconfinedTestDispatcher()) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, backgroundScope)
        controller.start()
        controller.onServiceCreated()
        controller.sendTask("任务")
        advanceUntilIdle()

        engine.emit(AgentEvent.AgentEnd(emptyList()))
        advanceUntilIdle()
        val fallback = callbacks.outcomes.lastOrNull()
        assertNotNull(fallback)
        if (fallback != null) {
            assertEquals(TaskOutcomeKind.SUCCESS, fallback.kind)
            assertEquals("任务完成", fallback.summary)
        }

        controller.sendTask("第二次任务")
        advanceUntilIdle()
        engine.emit(AgentEvent.AgentEnd(listOf(ChatMessage.assistant("长".repeat(200)))))
        advanceUntilIdle()

        assertEquals(2, callbacks.outcomes.size)
        assertEquals(2, callbacks.foregroundStarts)
        assertEquals(160, callbacks.outcomes.last().summary.length)

        controller.sendTask("第三次任务")
        advanceUntilIdle()
        engine.emit(AgentEvent.AgentEnd(listOf(ChatMessage.assistant(""))))
        advanceUntilIdle()

        assertEquals(3, callbacks.outcomes.size)
        assertEquals("任务完成", callbacks.outcomes.last().summary)
    }
}
