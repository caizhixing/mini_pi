package com.mini.pi.shared.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * V3-02 的 `CapabilityRegistry(probes: List<CapabilityProbe>)` 只按接口类型接收探针，
 * SAM 转换只对 lambda 生效，类实例必须 `: CapabilityProbe` 才能塞进同一个 List。
 */
class ProbeContractTest {
    @Test
    fun registryAcceptsProbeInstances() {
        val probe: CapabilityProbe = ProbeFixture

        val states = listOf(probe).map { it.probe() }

        assertEquals(ProbeFixture.probe(), states.single())
    }

    @Test
    fun lambdaProbeSharesTheSameType() {
        val lambdaProbe = CapabilityProbe { listOf(ProbeFixture.probe().single()) }

        assertTrue(lambdaProbe is CapabilityProbe)
        assertEquals(ProbeFixture.probe(), lambdaProbe.probe())
    }

    private object ProbeFixture : CapabilityProbe {
        private val state = CapabilityState(Capability.WORKSPACE, CapabilityStatus.GRANTED, effective = true)

        override fun probe(): List<CapabilityState> = listOf(state)
    }
}
