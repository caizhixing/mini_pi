package com.mini.pi.shared.domain.impl

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ToolCall
import com.mini.pi.core.platform.JvmWorkspace
import com.mini.pi.core.tool.AgentTool
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BashConfirmationTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun bashTool(root: File, shell: FakeShell, broker: ConfirmationBroker): AgentTool =
        ToolSetFactory.assemble(JvmWorkspace(File(root, "workspace").apply { mkdirs() }), shell, broker)
            .first { it.spec.name == "bash" }

    private fun bashCall(command: String): ToolCall =
        ToolCall(id = "call-1", name = "bash", argumentsJson = "{\"command\":\"$command\"}")

    @Test
    fun readOnlyModeBlocksWriteCommandWithoutTouchingShell() = runTest {
        val broker = ConfirmationBroker(readOnly = { true })
        val requests = collectRequests(broker)
        val shell = FakeShell()

        val result = bashTool(temp.root, shell, broker).execute(bashCall("rm -rf build"))

        assertTrue(result.isError)
        assertEquals("只读模式已开启", result.content)
        assertTrue(shell.commands.isEmpty())
        assertTrue(requests.isEmpty())
    }

    @Test
    fun readOnlyModeStillRunsReadOnlyCommand() = runTest {
        val broker = ConfirmationBroker(readOnly = { true })
        val requests = collectRequests(broker)
        val shell = FakeShell()

        val result = bashTool(temp.root, shell, broker).execute(bashCall("ls -la"))

        assertFalse(result.isError)
        assertEquals(listOf("ls -la"), shell.commands)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun writeCommandAwaitsAllowThenExecutes() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        val shell = FakeShell()
        val tool = bashTool(temp.root, shell, broker)
        val pending = async(UnconfinedTestDispatcher(testScheduler)) { tool.execute(bashCall("rm -rf build")) }
        runCurrent()

        assertEquals(1, requests.size)
        assertTrue(shell.commands.isEmpty())

        broker.resolve(requests[0].id, ConfirmationDecision.ALLOW)
        runCurrent()

        assertFalse(pending.await().isError)
        assertEquals(listOf("rm -rf build"), shell.commands)
    }

    @Test
    fun deniedWriteCommandNeverReachesShell() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        val shell = FakeShell()
        val tool = bashTool(temp.root, shell, broker)
        val pending = async(UnconfinedTestDispatcher(testScheduler)) { tool.execute(bashCall("rm -rf build")) }
        runCurrent()

        assertEquals(1, requests.size)
        broker.resolve(requests[0].id, ConfirmationDecision.DENY)
        runCurrent()

        val result = pending.await()
        assertTrue(result.isError)
        assertEquals("用户拒绝执行", result.content)
        assertTrue(shell.commands.isEmpty())
    }

    @Test
    fun alwaysPermitSkipsPromptForSamePrefix() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        val shell = FakeShell()
        val tool = bashTool(temp.root, shell, broker)
        val pending = async(UnconfinedTestDispatcher(testScheduler)) { tool.execute(bashCall("rm -rf build")) }
        runCurrent()

        assertEquals(1, requests.size)
        broker.resolve(requests[0].id, ConfirmationDecision.ALWAYS)
        runCurrent()
        assertFalse(pending.await().isError)

        val second = tool.execute(bashCall("rm -rf build/one"))

        assertFalse(second.isError)
        assertEquals(listOf("rm -rf build", "rm -rf build/one"), shell.commands)
        assertEquals(1, requests.size)
    }

    @Test
    fun readOnlyCommandInWritableModeSkipsPrompt() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        val shell = FakeShell()

        val result = bashTool(temp.root, shell, broker).execute(bashCall("ls -la"))

        assertFalse(result.isError)
        assertEquals(listOf("ls -la"), shell.commands)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun closeRejectsPendingWriteCommandInsteadOfHanging() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        val shell = FakeShell()
        val tool = bashTool(temp.root, shell, broker)
        val pending = async(UnconfinedTestDispatcher(testScheduler)) { tool.execute(bashCall("rm -rf build")) }
        runCurrent()

        assertEquals(1, requests.size)
        broker.close()
        runCurrent()

        val result = pending.await()
        assertTrue(result.isError)
        assertEquals("会话已关闭", result.content)
        assertTrue(shell.commands.isEmpty())
    }
}
