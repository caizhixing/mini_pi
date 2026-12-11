package com.mini.pi.shared.domain.impl

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.shared.domain.ToolGateProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolGateProviderTest {
    private fun request(command: String): ConfirmationRequest = ConfirmationRequest("", command, "测试确认")

    @Test
    fun brokerImplementsGate() = runTest {
        val broker: ToolGateProvider = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker as ConfirmationBroker)
        val decisions = mutableListOf<ConfirmationDecision>()
        launch { decisions += broker.gateFor("write").confirm(request("a.txt")) }
        runCurrent()

        assertEquals(1, requests.size)
        assertEquals("a.txt", requests.first().command)

        broker.resolve(requests.first().id, ConfirmationDecision.ALLOW)
        runCurrent()

        assertEquals(listOf(ConfirmationDecision.ALLOW), decisions)
        assertTrue(requests.first().id.isNotBlank())
    }

    @Test
    fun gateFromBrokerHonoursDeny() = runTest {
        val broker = ConfirmationBroker(readOnly = { false })
        val requests = collectRequests(broker)
        val decisions = mutableListOf<ConfirmationDecision>()
        launch { decisions += broker.gateFor("write").confirm(request("b.txt")) }
        runCurrent()

        broker.resolve(requests.first().id, ConfirmationDecision.DENY)
        runCurrent()

        assertEquals(listOf(ConfirmationDecision.DENY), decisions)
    }
}
