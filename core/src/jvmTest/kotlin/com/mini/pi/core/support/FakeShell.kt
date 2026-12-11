package com.mini.pi.core.support

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.Shell
import com.mini.pi.core.ShellResult
import com.mini.pi.core.ToolCall
import com.mini.pi.core.platform.JvmWorkspace
import java.io.Closeable
import java.io.File
import java.nio.file.Files

internal class FakeShell(
    private val respond: (String) -> ShellResult = { command ->
        ShellResult(command = command, stdout = "", stderr = "", exitCode = 0)
    },
) : Shell {
    data class Invocation(val command: String, val cwd: String, val timeoutMs: Long)

    val invocations: MutableList<Invocation> = mutableListOf()

    var killAllCount: Int = 0
        private set

    override suspend fun run(command: String, cwd: String, timeoutMs: Long): ShellResult {
        invocations += Invocation(command = command, cwd = cwd, timeoutMs = timeoutMs)
        return respond(command)
    }

    override fun killAll() {
        killAllCount += 1
    }
}

internal class RecordingConfirmationGate(
    private val decision: ConfirmationDecision,
) : ConfirmationGate {
    val requests: MutableList<ConfirmationRequest> = mutableListOf()

    override suspend fun confirm(request: ConfirmationRequest): ConfirmationDecision {
        requests += request
        return decision
    }
}

internal class TempWorkspace(name: String) : Closeable {
    val root: File = Files.createTempDirectory(name).toFile()
    val workspace: JvmWorkspace = JvmWorkspace(root)

    override fun close() {
        root.deleteRecursively()
    }
}

internal fun toolCall(toolName: String, argumentsJson: String, id: String = "call-1"): ToolCall =
    ToolCall(id = id, name = toolName, argumentsJson = argumentsJson)

internal fun allowingGate(): ConfirmationGate = ConfirmationGate { ConfirmationDecision.ALLOW }
