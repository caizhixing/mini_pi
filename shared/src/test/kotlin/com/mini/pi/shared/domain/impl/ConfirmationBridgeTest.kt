package com.mini.pi.shared.domain.impl

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmationBridgeTest {
    private fun request(command: String): ConfirmationRequest = ConfirmationRequest("", command, "测试确认")

    @Test
    fun allowPublishesRequestAndResolvesAllowed() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        val decisions = mutableListOf<BrokerDecision>()
        backgroundScope.launch { decisions += broker.awaitDecision("write", request("a.txt")) }
        runCurrent()

        assertEquals(1, requests.size)
        assertEquals("a.txt", requests.first().command)
        assertTrue(requests.first().id.isNotBlank())

        broker.resolve(requests.first().id, ConfirmationDecision.ALLOW)
        runCurrent()

        assertEquals(listOf(BrokerDecision.Allowed), decisions)
    }

    @Test
    fun denyResolvesWithUserRejectionReason() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        val decisions = mutableListOf<BrokerDecision>()
        backgroundScope.launch { decisions += broker.awaitDecision("bash", request("rm -rf build/")) }
        runCurrent()

        broker.resolve(requests.first().id, ConfirmationDecision.DENY)
        runCurrent()

        val denied = decisions.single()
        assertTrue(denied is BrokerDecision.Denied)
        assertEquals("用户拒绝执行", (denied as BrokerDecision.Denied).reason)
    }

    @Test
    fun alwaysPermitsSameToolAndCommandPrefixWithoutSecondPopup() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        val decisions = mutableListOf<BrokerDecision>()
        backgroundScope.launch { decisions += broker.awaitDecision("bash", request("rm -rf build/")) }
        runCurrent()
        broker.resolve(requests.first().id, ConfirmationDecision.ALWAYS)
        runCurrent()

        backgroundScope.launch { decisions += broker.awaitDecision("bash", request("rm -rf build/lib")) }
        runCurrent()

        assertEquals(1, requests.size)
        assertEquals(listOf(BrokerDecision.Allowed, BrokerDecision.Allowed), decisions)
    }

    @Test
    fun alwaysDoesNotPermitOtherTool() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        backgroundScope.launch { broker.awaitDecision("write", request("a.txt")) }
        runCurrent()
        broker.resolve(requests.first().id, ConfirmationDecision.ALWAYS)

        backgroundScope.launch { broker.awaitDecision("bash", request("a.txt")) }
        runCurrent()

        assertEquals(2, requests.size)
    }

    @Test
    fun readOnlyBlocksWithoutPublishingRequest() = runTest {
        val broker = ConfirmationBroker(readOnly = { true })
        val requests = collectRequests(broker)
        val decisions = mutableListOf<BrokerDecision>()

        backgroundScope.launch { decisions += broker.awaitDecision("write", request("a.txt")) }
        runCurrent()

        assertTrue(requests.isEmpty())
        val denied = decisions.single()
        assertTrue(denied is BrokerDecision.Denied)
        assertEquals("只读模式已开启", (denied as BrokerDecision.Denied).reason)
    }

    @Test
    fun closeResolvesPendingRequestWithSessionClosed() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        val decisions = mutableListOf<BrokerDecision>()
        backgroundScope.launch { decisions += broker.awaitDecision("write", request("a.txt")) }
        runCurrent()

        broker.close()
        runCurrent()

        assertEquals(1, requests.size)
        val denied = decisions.single()
        assertEquals("会话已关闭", (denied as BrokerDecision.Denied).reason)
    }

    @Test
    fun newRequestCancelsPreviousPending() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        val decisions = mutableListOf<BrokerDecision>()
        backgroundScope.launch { decisions += broker.awaitDecision("write", request("a.txt")) }
        runCurrent()
        backgroundScope.launch { decisions += broker.awaitDecision("write", request("b.txt")) }
        runCurrent()

        assertEquals(2, requests.size)
        assertEquals("会话已关闭", (decisions.first() as BrokerDecision.Denied).reason)

        broker.resolve(requests[1].id, ConfirmationDecision.ALLOW)
        runCurrent()
        assertEquals(BrokerDecision.Allowed, decisions[1])
    }

    @Test
    fun gateMapsDenyToDenyDecision() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        var decision: ConfirmationDecision? = null
        backgroundScope.launch { decision = broker.gateFor("bash").confirm(request("npm install")) }
        runCurrent()

        broker.resolve(requests.first().id, ConfirmationDecision.DENY)
        runCurrent()

        assertEquals(ConfirmationDecision.DENY, decision)
    }

    @Test
    fun confirmingToolBlocksWriteInReadOnlyWithoutDelegating() = runTest {
        val broker = ConfirmationBroker(readOnly = { true })
        val requests = collectRequests(broker)
        val delegate = RecordingTool("write")
        val tool = ConfirmingTool(delegate, broker)
        val call = ToolCall("id-1", "write", "{\"path\":\"a.txt\",\"content\":\"x\"}")

        val result = tool.execute(call)

        assertTrue(result.isError)
        assertEquals("只读模式已开启", result.content)
        assertEquals(0, delegate.executions)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun confirmingToolExecutesDelegateAfterAllow() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        val delegate = RecordingTool("edit")
        val tool = ConfirmingTool(delegate, broker)
        var result: ToolResult? = null

        backgroundScope.launch {
            result = tool.execute(ToolCall("id-2", "edit", "{\"path\":\"src/Main.kt\",\"old_text\":\"a\"}"))
        }
        runCurrent()

        assertEquals(1, requests.size)
        assertEquals("src/Main.kt", requests.first().command)
        assertFalse(delegate.executions > 0)

        broker.resolve(requests.first().id, ConfirmationDecision.ALLOW)
        runCurrent()

        assertEquals(1, delegate.executions)
        assertEquals("ok", result?.content)
    }
}
