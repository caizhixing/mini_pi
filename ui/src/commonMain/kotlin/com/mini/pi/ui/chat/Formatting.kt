package com.mini.pi.ui.chat

import kotlin.math.roundToInt

internal fun formatTokenCount(tokens: Int): String = when {
    tokens >= 1_000_000 -> formatScaled(tokens, 100_000, "M")
    tokens >= 1_000 -> formatScaled(tokens, 100, "k")
    else -> tokens.toString()
}

private fun formatScaled(value: Int, divisor: Int, suffix: String): String {
    val scaled = (value.toDouble() / divisor).roundToInt()
    val whole = scaled / 10
    val fraction = scaled % 10
    return "$whole.$fraction$suffix"
}

internal fun formatCostUsd(cost: Double): String {
    val clamped = if (cost < 0.0) 0.0 else cost
    val units = (clamped * 10_000).roundToInt()
    val whole = units / 10_000
    val fraction = (units % 10_000).toString().padStart(4, '0')
    return "$$whole.$fraction"
}

internal fun toolStatusLabel(isPending: Boolean, isError: Boolean): String = when {
    isPending -> "执行中"
    isError -> "失败"
    else -> "完成"
}
