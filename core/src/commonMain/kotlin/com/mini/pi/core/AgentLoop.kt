package com.mini.pi.core

import com.mini.pi.core.tool.AgentEventEmitter
import com.mini.pi.core.tool.AgentLoopHooks
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.core.tool.AgentLoopResult

/**
 * 双层循环：内层续跑工具，外层接 steering / followUp。
 *
 * 移植自 pi `packages/agent/src/agent-loop.ts` 的 runLoop / executeToolCalls /
 * failToolCallsFromTruncatedMessage / streamAssistantResponse。
 *
 * 契约：
 * - 请求失败不抛异常，编码为 stopReason=ERROR/ABORTED 的 assistant 消息。
 * - 一批工具并行执行，结果按模型给出的顺序返回。
 * - length + toolCall 时整批作废，给每个调用补 isError 结果并结束本轮。
 */
class AgentLoop(
    private val config: AgentConfig,
    private val provider: LlmProvider,
    private val tools: List<AgentTool>,
    private val hooks: AgentLoopHooks = AgentLoopHooks(),
) {
    suspend fun run(
        context: List<ChatMessage>,
        newMessages: List<ChatMessage>,
        emit: AgentEventEmitter,
    ): AgentLoopResult {
        // STUB: 由 core-loop 任务实现（移植 pi agent-loop.ts）。
        throw PicoException(ErrorCategory.MODEL, "agent loop 尚未实现")
    }
}
