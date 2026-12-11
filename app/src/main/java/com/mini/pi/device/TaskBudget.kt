package com.mini.pi.device

enum class TaskBudgetLimit { STEPS, DURATION }

data class TaskBudgetTrip(
    val limit: TaskBudgetLimit,
    val steps: Int,
    val elapsedMs: Long,
)

/**
 * FR-S8：单任务最多 [maxSteps] 步 / [maxDurationMs] 毫秒。core 没有独立 Step 事件，
 * 步数按每次模型 turn（`AgentEvent.TurnStart`）计；超限只产出一次 [TaskBudgetTrip]，
 * 调用方不得重复 abort。
 */
class TaskBudget(
    val maxSteps: Int = DEFAULT_MAX_STEPS,
    val maxDurationMs: Long = DEFAULT_MAX_DURATION_MS,
) {
    private var startedAtMillis: Long? = null
    private var steps = 0
    private var trip: TaskBudgetTrip? = null

    val stepCount: Int get() = steps

    fun start(nowMillis: Long) {
        startedAtMillis = nowMillis
        steps = 0
        trip = null
    }

    fun onStep(nowMillis: Long): TaskBudgetTrip? {
        val startedAt = startedAtMillis ?: return null
        steps += 1
        return evaluate(startedAt, nowMillis)
    }

    fun onTick(nowMillis: Long): TaskBudgetTrip? {
        val startedAt = startedAtMillis ?: return null
        return evaluate(startedAt, nowMillis)
    }

    fun stop() {
        startedAtMillis = null
        trip = null
    }

    private fun evaluate(startedAt: Long, nowMillis: Long): TaskBudgetTrip? {
        if (trip != null) return null
        val elapsedMs = nowMillis - startedAt
        val limit = when {
            steps > maxSteps -> TaskBudgetLimit.STEPS
            elapsedMs > maxDurationMs -> TaskBudgetLimit.DURATION
            else -> return null
        }
        return TaskBudgetTrip(limit = limit, steps = steps, elapsedMs = elapsedMs).also { trip = it }
    }

    companion object {
        const val DEFAULT_MAX_STEPS = 40
        const val DEFAULT_MAX_DURATION_MS = 600_000L
    }
}
