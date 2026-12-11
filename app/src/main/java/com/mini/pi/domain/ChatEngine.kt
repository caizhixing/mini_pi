package com.mini.pi.domain

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.AgentState
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.SessionSummary
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * ViewModel 唯一依赖的引擎门面。真实实现负责装配 core 的 Agent /
 * SessionStore / 工具 / provider；测试实现可以是假的。
 *
 * 线程约定：所有函数在主线程调用；内部异步工作由实现自己调度。
 */
interface ChatEngine {
    val state: StateFlow<AgentState>
    val events: SharedFlow<AgentEvent>
    val confirmations: SharedFlow<ConfirmationRequest>
    val settings: StateFlow<AppSettings>
    val sessions: StateFlow<List<SessionSummary>>

    /** 加载设置并恢复最近会话。未配置 API Key 时返回 false。 */
    suspend fun initialize(): Boolean

    fun send(text: String)

    fun steer(text: String)

    fun abort()

    suspend fun newSession()

    suspend fun openSession(sessionId: String)

    suspend fun refreshSessions()

    suspend fun compact(focus: String?): Boolean

    /** 保存设置；实现负责持久化，并在下一轮请求前生效。 */
    suspend fun updateSettings(newSettings: AppSettings)

    fun resolveConfirmation(requestId: String, decision: ConfirmationDecision)

    fun close()
}
