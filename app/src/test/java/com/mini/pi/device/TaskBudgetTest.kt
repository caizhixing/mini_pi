package com.mini.pi.device

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ErrorCategory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TaskBudgetTest {
    @After
    fun resetTileRuntime() {
        TileRuntime.setRunning(false)
    }

    @Test
    fun stepsAndDuration() = runTest(UnconfinedTestDispatcher()) {
        verifyStepsLimit(this)
        verifyDurationLimit(this)
    }

    private suspend fun verifyStepsLimit(scope: TestScope) {
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(engine, callbacks, scope.backgroundScope)
        controller.start()
        controller.onServiceCreated()
        controller.sendTask("长任务")
        scope.advanceUntilIdle()

        repeat(EXPECTED_MAX_STEPS) {
            engine.emit(AgentEvent.TurnStart)
            scope.advanceUntilIdle()
        }
        assertTrue(callbacks.outcomes.isEmpty())
        assertTrue(TileRuntime.running.value)

        engine.emit(AgentEvent.TurnStart)
        scope.advanceUntilIdle()

        assertEquals(1, engine.calls.count { it == "abort" })
        assertEquals(1, callbacks.outcomes.size)
        assertEquals(1, callbacks.errors.size)
        assertEquals("任务步数超过上限，已停止", callbacks.errors.single())
        assertFalse(TileRuntime.running.value)
        val outcome = callbacks.outcomes.singleOrNull()
        assertNotNull(outcome)
        if (outcome != null) {
            assertEquals(TaskOutcomeKind.FAILURE, outcome.kind)
            assertEquals("任务步数超过上限，已停止", outcome.summary)
        }

        engine.emit(AgentEvent.AgentEnd(listOf(ChatMessage.assistant("迟到的完成"))))
        scope.advanceUntilIdle()
        assertEquals(1, callbacks.outcomes.size)
    }

    private suspend fun verifyDurationLimit(scope: TestScope) {
        val clock = FakeClock()
        val engine = FakeChatEngine()
        val callbacks = RecordingCallbacks()
        val controller = newController(
            engine = engine,
            callbacks = callbacks,
            scope = scope.backgroundScope,
            clock = clock,
        )
        controller.start()
        controller.onServiceCreated()
        controller.sendTask("慢任务")
        scope.advanceUntilIdle()

        clock.nowMillis = 1_000L + EXPECTED_MAX_DURATION_MS + 1
        controller.onBudgetTick()

        assertEquals(listOf("initialize", "newSession", "send", "abort"), engine.calls)
        assertEquals(1, callbacks.outcomes.size)
        assertEquals(1, callbacks.errors.size)
        assertEquals("任务时长超过上限，已停止", callbacks.errors.single())
        assertFalse(TileRuntime.running.value)
        val outcome = callbacks.outcomes.singleOrNull()
        assertNotNull(outcome)
        if (outcome != null) {
            assertEquals(TaskOutcomeKind.TIMEOUT, outcome.kind)
            assertEquals("任务时长超过上限，已停止", outcome.summary)
        }

        engine.emit(AgentEvent.Failure(ErrorCategory.MODEL, "超时后失败"))
        scope.advanceUntilIdle()
        assertEquals(1, callbacks.outcomes.size)
    }

    @Test
    fun inactiveAndTripStickiness() {
        val budget = TaskBudget()
        assertNull(budget.onStep(2_000L))
        assertEquals(0, budget.stepCount)
        assertNull(budget.onTick(2_000L))

        budget.start(1_000L)
        assertNull(budget.onStep(1_001L))
        assertEquals(1, budget.stepCount)
        assertNull(budget.onTick(1_000L + EXPECTED_MAX_DURATION_MS))

        budget.start(1_000L)
        var trip: TaskBudgetTrip? = null
        repeat(EXPECTED_MAX_STEPS) {
            trip = budget.onStep(1_000L)
        }
        assertNull(trip)
        assertEquals(EXPECTED_MAX_STEPS, budget.stepCount)

        trip = budget.onStep(1_000L)
        assertNotNull(trip)
        assertEquals(TaskBudgetLimit.STEPS, trip?.limit)
        assertNull(budget.onStep(1_000L))
        assertNull(budget.onTick(1_000L))

        budget.stop()
        assertNull(budget.onStep(1_000L))
        assertNull(budget.onTick(1_000L))
    }

    private companion object {
        const val EXPECTED_MAX_STEPS = 40
        const val EXPECTED_MAX_DURATION_MS = 600_000L
    }
}
