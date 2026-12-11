package com.mini.pi.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * 一条消息的角色。与 OpenAI 兼容 API 的 role 一一对应。
 */
@Serializable
enum class MessageRole {
    @SerialName("system") SYSTEM,
    @SerialName("user") USER,
    @SerialName("assistant") ASSISTANT,
    @SerialName("tool") TOOL,
}

/**
 * assistant 消息的终止原因。错误/中断也是数据，不是异常（与 pi 的 stopReason 一致）。
 */
@Serializable
enum class StopReason {
    @SerialName("stop") STOP,
    @SerialName("toolUse") TOOL_USE,
    @SerialName("length") LENGTH,
    @SerialName("error") ERROR,
    @SerialName("aborted") ABORTED,
}

/**
 * 一次模型请求的 token 用量。
 */
@Serializable
data class Usage(
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
    val cachedInputTokens: Int = 0,
) {
    val totalTokens: Int get() = inputTokens + outputTokens

    operator fun plus(other: Usage): Usage = Usage(
        inputTokens = inputTokens + other.inputTokens,
        outputTokens = outputTokens + other.outputTokens,
        cachedInputTokens = cachedInputTokens + other.cachedInputTokens,
    )
}

/**
 * 模型发起的一次工具调用。argumentsJson 保留模型原始参数文本，
 * 解析失败时作为 toolResult 原样回传，由模型自己修正。
 */
@Serializable
data class ToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String = "{}",
)

/**
 * transcript 中唯一的消息类型。toolResult 也用 TOOL 角色的消息表达。
 */
@Serializable
data class ChatMessage(
    val role: MessageRole,
    val content: String = "",
    val toolCalls: List<ToolCall> = emptyList(),
    val toolCallId: String? = null,
    val toolName: String? = null,
    val isError: Boolean = false,
    val usage: Usage? = null,
    val stopReason: StopReason? = null,
    val createdAt: Long = 0L,
) {
    val hasToolCalls: Boolean get() = toolCalls.isNotEmpty()

    companion object {
        fun system(content: String): ChatMessage = ChatMessage(MessageRole.SYSTEM, content)

        fun user(content: String): ChatMessage = ChatMessage(MessageRole.USER, content)

        fun assistant(
            content: String,
            toolCalls: List<ToolCall> = emptyList(),
            usage: Usage? = null,
            stopReason: StopReason = if (toolCalls.isEmpty()) StopReason.STOP else StopReason.TOOL_USE,
        ): ChatMessage = ChatMessage(
            role = MessageRole.ASSISTANT,
            content = content,
            toolCalls = toolCalls,
            usage = usage,
            stopReason = stopReason,
        )

        fun toolResult(
            toolCallId: String,
            toolName: String,
            content: String,
            isError: Boolean = false,
        ): ChatMessage = ChatMessage(
            role = MessageRole.TOOL,
            content = content,
            toolCallId = toolCallId,
            toolName = toolName,
            isError = isError,
        )
    }
}

/**
 * 工具定义里对模型可见的声明。
 */
@Serializable
data class ToolSpec(
    val name: String,
    val label: String,
    val description: String,
    val parametersJson: String,
)

/**
 * 工具执行结果。terminate 全票为 true 时才跳过续跑请求（与 pi 一致）。
 */
@Serializable
data class ToolResult(
    val toolCallId: String,
    val toolName: String,
    val content: String,
    val isError: Boolean = false,
    val terminate: Boolean = false,
    val durationMs: Long = 0L,
)

/**
 * 失败归因标签：模型层 / 工具层 / 会话层 / 用户中断。
 */
@Serializable
enum class ErrorCategory {
    @SerialName("model") MODEL,
    @SerialName("tool") TOOL,
    @SerialName("session") SESSION,
    @SerialName("user") USER,
}

/**
 * 工具调用前确认请求。command 只用于展示，不含敏感信息。
 */
data class ConfirmationRequest(
    val id: String,
    val command: String,
    val reason: String,
)

enum class ConfirmationDecision {
    ALLOW,
    DENY,
    ALWAYS,
}

fun interface ConfirmationGate {
    suspend fun confirm(request: ConfirmationRequest): ConfirmationDecision
}

/**
 * 工具执行时注入的工作区。所有路径都相对于 rootPath，越界一律拒绝。
 */
interface Workspace {
    val rootPath: String

    fun resolvePath(path: String): PathCheck

    suspend fun readText(path: String): String

    suspend fun writeText(path: String, content: String, createParents: Boolean = true)

    suspend fun list(path: String): List<FileEntry>

    suspend fun stat(path: String): FileEntry?

    suspend fun editText(
        path: String,
        oldText: String,
        newText: String,
        expectedModifiedAt: Long? = null,
    ): EditOutcome
}

sealed interface PathCheck {
    data class Allowed(val absolutePath: String) : PathCheck

    data class Denied(val reason: String) : PathCheck
}

data class FileEntry(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val modifiedAt: Long,
)

sealed interface EditOutcome {
    data class Applied(val replacements: Int, val modifiedAt: Long) : EditOutcome

    data class NotFound(val message: String) : EditOutcome

    data class NotUnique(val matches: Int, val message: String) : EditOutcome

    data class Conflict(val message: String) : EditOutcome
}

/**
 * shell 执行结果。非零退出码是正常数据，不是异常。
 */
data class ShellResult(
    val command: String,
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val timedOut: Boolean = false,
    val durationMs: Long = 0L,
    val truncated: Boolean = false,
)

/**
 * 命令执行器。JVM / Android 各自实现，负责完整的进程生命周期。
 */
interface Shell {
    suspend fun run(command: String, cwd: String, timeoutMs: Long): ShellResult

    fun killAll()
}

/**
 * 工具执行需要的参数解析辅助。
 */
object ToolArgs {
    fun parse(toolCall: ToolCall): Result<JsonObject> = runCatching {
        kotlinx.serialization.json.Json.parseToJsonElement(toolCall.argumentsJson) as JsonObject
    }
}
