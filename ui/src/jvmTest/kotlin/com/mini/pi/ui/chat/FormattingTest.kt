package com.mini.pi.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingTest {

    @Test
    fun tokenCountIsScaledWithOneDecimal() {
        assertEquals("0", formatTokenCount(0))
        assertEquals("999", formatTokenCount(999))
        assertEquals("1.0k", formatTokenCount(1_000))
        assertEquals("12.3k", formatTokenCount(12_300))
        assertEquals("1.5M", formatTokenCount(1_500_000))
    }

    @Test
    fun costUsdUsesFourDecimalsAndClampsNegative() {
        assertEquals("$0.0000", formatCostUsd(0.0))
        assertEquals("$0.0012", formatCostUsd(0.001234))
        assertEquals("$1.5000", formatCostUsd(1.5))
        assertEquals("$0.0000", formatCostUsd(-1.0))
    }

    @Test
    fun toolStatusLabelReflectsLifecycle() {
        assertEquals("执行中", toolStatusLabel(isPending = true, isError = false))
        assertEquals("失败", toolStatusLabel(isPending = false, isError = true))
        assertEquals("完成", toolStatusLabel(isPending = false, isError = false))
    }
}
