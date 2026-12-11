package com.mini.pi.core.tool

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ShellResult
import com.mini.pi.core.support.FakeShell
import com.mini.pi.core.support.RecordingConfirmationGate
import com.mini.pi.core.support.allowingGate
import com.mini.pi.core.support.toolCall
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BashToolTest {
    @Test
    fun returnsStdoutStderrAndExitCode() = runBlocking {
        val shell = FakeShell { command -> ShellResult(command = command, stdout = "hi\n", stderr = "", exitCode = 0) }
        val tool = BashTool(shell, allowingGate())

        val result = tool.executeValidated(toolCall("bash", """{"command":"echo hi"}"""))

        assertFalse(result.isError)
        assertTrue(result.content.contains("退出码：0"))
        assertTrue(result.content.contains("hi\n"))
    }

    @Test
    fun truncatesOutputOverFiftyKilobytes() = runBlocking {
        val big = "a".repeat(60_000)
        val shell = FakeShell { command -> ShellResult(command = command, stdout = big, stderr = "", exitCode = 0) }
        val tool = BashTool(shell, allowingGate())

        val result = tool.executeValidated(toolCall("bash", """{"command":"cat big.txt"}"""))

        assertFalse(result.isError)
        assertTrue(result.content.contains("已截断"))
        assertTrue(result.content.length < 60_000)
    }

    @Test
    fun timeoutIsErrorAndKillsProcess() = runBlocking {
        val shell = FakeShell { command -> ShellResult(command = command, stdout = "", stderr = "killed", exitCode = -1, timedOut = true) }
        val tool = BashTool(shell, allowingGate())

        val result = tool.executeValidated(toolCall("bash", """{"command":"sleep 10","timeoutMs":1000}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("超时"))
        assertTrue(result.content.contains("进程已终止"))
        assertEquals(1000L, shell.invocations.single().timeoutMs)
    }

    @Test
    fun missingCommandReportsExitCode127() = runBlocking {
        val shell = FakeShell { command -> ShellResult(command = command, stdout = "", stderr = "command not found", exitCode = 127) }
        val tool = BashTool(shell, allowingGate())

        val result = tool.executeValidated(toolCall("bash", """{"command":"no-such-command-xyz"}"""))

        assertFalse(result.isError)
        assertTrue(result.content.contains("退出码：127"))
        assertTrue(result.content.contains("command not found"))
    }

    @Test
    fun deniedCommandIsNotExecuted() = runBlocking {
        val shell = FakeShell()
        val gate = RecordingConfirmationGate(ConfirmationDecision.DENY)
        val tool = BashTool(shell, gate)

        val result = tool.executeValidated(toolCall("bash", """{"command":"rm -rf build"}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("用户拒绝执行"))
        assertTrue(shell.invocations.isEmpty())
        assertEquals("rm -rf build", gate.requests.single().command)
    }

    @Test
    fun allowRunsCommandAndRecordsRequest() = runBlocking {
        val shell = FakeShell()
        val gate = RecordingConfirmationGate(ConfirmationDecision.ALLOW)
        val tool = BashTool(shell, gate)

        val result = tool.executeValidated(toolCall("bash", """{"command":"rm -rf build"}"""))

        assertFalse(result.isError)
        assertEquals(1, gate.requests.size)
        assertEquals("rm -rf build", shell.invocations.single().command)
    }

    @Test
    fun alwaysRunsCommandAndRecordsRequest() = runBlocking {
        val shell = FakeShell()
        val gate = RecordingConfirmationGate(ConfirmationDecision.ALWAYS)
        val tool = BashTool(shell, gate)

        val result = tool.executeValidated(toolCall("bash", """{"command":"rm -rf build"}"""))

        assertFalse(result.isError)
        assertEquals(1, gate.requests.size)
        assertEquals(1, shell.invocations.size)
    }

    @Test
    fun readOnlyCommandSkipsConfirmation() = runBlocking {
        val shell = FakeShell { command -> ShellResult(command = command, stdout = "a.txt\n", stderr = "", exitCode = 0) }
        val gate = RecordingConfirmationGate(ConfirmationDecision.DENY)
        val tool = BashTool(shell, gate)

        val result = tool.executeValidated(toolCall("bash", """{"command":"ls"}"""))

        assertFalse(result.isError)
        assertTrue(gate.requests.isEmpty())
        assertEquals(1, shell.invocations.size)
    }

    @Test
    fun ampersandSeparatorRequiresConfirmation() = runBlocking {
        val shell = FakeShell()
        val gate = RecordingConfirmationGate(ConfirmationDecision.DENY)
        val tool = BashTool(shell, gate)

        val result = tool.executeValidated(toolCall("bash", """{"command":"ls & rm -rf build"}"""))

        assertTrue(result.isError)
        assertEquals(1, gate.requests.size)
        assertTrue(shell.invocations.isEmpty())
    }

    @Test
    fun redirectRequiresConfirmation() = runBlocking {
        val shell = FakeShell()
        val gate = RecordingConfirmationGate(ConfirmationDecision.DENY)
        val tool = BashTool(shell, gate)

        val result = tool.executeValidated(toolCall("bash", """{"command":"echo hi > out.txt"}"""))

        assertTrue(result.isError)
        assertEquals(1, gate.requests.size)
        assertTrue(shell.invocations.isEmpty())
    }

    @Test
    fun commandWithoutRedirectSkipsConfirmation() = runBlocking {
        val shell = FakeShell { command -> ShellResult(command = command, stdout = "hi\n", stderr = "", exitCode = 0) }
        val gate = RecordingConfirmationGate(ConfirmationDecision.DENY)
        val tool = BashTool(shell, gate)

        val result = tool.executeValidated(toolCall("bash", """{"command":"echo hi"}"""))

        assertFalse(result.isError)
        assertTrue(gate.requests.isEmpty())
        assertEquals(1, shell.invocations.size)
    }

    @Test
    fun truncationKeepsMultibyteCharactersIntact() = runBlocking {
        val shell = FakeShell { command ->
            ShellResult(command = command, stdout = "中".repeat(30_000), stderr = "", exitCode = 0)
        }
        val tool = BashTool(shell, allowingGate())

        val result = tool.executeValidated(toolCall("bash", """{"command":"cat big.txt"}"""))

        assertTrue(result.content.contains("已截断"))
        val stdout = result.content.substringAfter("stdout:\n").substringBefore("\n[输出超过")
        assertTrue(stdout.isNotEmpty())
        assertTrue(stdout.all { it == '中' })
    }

    @Test
    fun interactivePagerRequiresConfirmation() = runBlocking {
        val shell = FakeShell()
        val gate = RecordingConfirmationGate(ConfirmationDecision.DENY)
        val tool = BashTool(shell, gate)

        val result = tool.executeValidated(toolCall("bash", """{"command":"less README.md"}"""))

        assertTrue(result.isError)
        assertEquals(1, gate.requests.size)
        assertTrue(shell.invocations.isEmpty())
    }

    @Test
    fun defaultTimeoutIsOneHundredTwentySeconds() = runBlocking {
        val shell = FakeShell()
        val tool = BashTool(shell, allowingGate())

        tool.executeValidated(toolCall("bash", """{"command":"echo hi"}"""))

        val invocation = shell.invocations.single()
        assertEquals(120_000L, invocation.timeoutMs)
        assertEquals(".", invocation.cwd)
    }
}
