package com.mini.pi.shared.domain.impl

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.shared.domain.ToolGateProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

internal sealed interface BrokerDecision {
    data object Allowed : BrokerDecision
    data class Denied(val reason: String) : BrokerDecision
}

/**
 * ALLOW/DENY/ALWAYS 的挂起式确认桥：请求方挂起等待 UI 决议。
 * ALWAYS 的许可按「工具 + 命令前缀（前 48 字符）」记在内存里，进程重启即失效。
 * 任一时刻只保留一个挂起请求；新请求到来会先取消旧请求（返回「会话已关闭」），
 * 避免 UI 上面出现不再可决议的旧弹窗。
 */
internal class ConfirmationBroker(
    private val readOnly: () -> Boolean,
) : ToolGateProvider {
    private data class Pending(
        val toolName: String,
        val request: ConfirmationRequest,
        val deferred: CompletableDeferred<BrokerDecision>,
    )

    private data class Permit(val toolName: String, val prefix: String)

    private val _requests = MutableSharedFlow<ConfirmationRequest>(extraBufferCapacity = 16)
    val requests: SharedFlow<ConfirmationRequest> = _requests.asSharedFlow()
    private val pending = LinkedHashMap<String, Pending>()
    private val permits = mutableListOf<Permit>()
    private var sequence = 0
    private var closed = false

    override fun gateFor(toolName: String): ConfirmationGate = ConfirmationGate { request ->
        when (val decision = awaitDecision(toolName, request)) {
            BrokerDecision.Allowed -> ConfirmationDecision.ALLOW
            is BrokerDecision.Denied -> ConfirmationDecision.DENY
        }
    }

    suspend fun awaitDecision(toolName: String, request: ConfirmationRequest): BrokerDecision {
        if (closed) return BrokerDecision.Denied(SESSION_CLOSED)
        if (readOnly()) return BrokerDecision.Denied(READ_ONLY)
        if (permits.any { it.toolName == toolName && request.command.startsWith(it.prefix) }) {
            return BrokerDecision.Allowed
        }
        cancelAll(SESSION_CLOSED)
        sequence += 1
        val id = "confirm-$sequence"
        val published = request.copy(id = id)
        val deferred = CompletableDeferred<BrokerDecision>()
        pending[id] = Pending(toolName, published, deferred)
        _requests.emit(published)
        return deferred.await()
    }

    fun resolve(requestId: String, decision: ConfirmationDecision) {
        val entry = pending.remove(requestId) ?: return
        when (decision) {
            ConfirmationDecision.ALLOW -> entry.deferred.complete(BrokerDecision.Allowed)
            ConfirmationDecision.DENY -> entry.deferred.complete(BrokerDecision.Denied("用户拒绝执行"))
            ConfirmationDecision.ALWAYS -> {
                permits += Permit(entry.toolName, entry.request.command.take(48))
                entry.deferred.complete(BrokerDecision.Allowed)
            }
        }
    }

    fun cancelAll() {
        cancelAll(SESSION_CLOSED)
    }

    fun close() {
        closed = true
        cancelAll(SESSION_CLOSED)
        permits.clear()
    }

    private fun cancelAll(reason: String) {
        if (pending.isEmpty()) return
        pending.values.forEach { it.deferred.complete(BrokerDecision.Denied(reason)) }
        pending.clear()
    }

    companion object {
        private const val SESSION_CLOSED = "会话已关闭"
        private const val READ_ONLY = "只读模式已开启"
    }
}
