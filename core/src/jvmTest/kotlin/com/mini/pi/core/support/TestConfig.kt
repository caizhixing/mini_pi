package com.mini.pi.core.support

import com.mini.pi.core.AgentConfig
import com.mini.pi.core.Usage

fun testConfig(
    maxTurns: Int = 6,
    maxOutputTokens: Int = 256,
    contextWindow: Int = 4_000,
    keepRecentTokens: Int = 500,
): AgentConfig = AgentConfig(
    model = "fake-model",
    contextWindow = contextWindow,
    maxOutputTokens = maxOutputTokens,
    temperature = 0.0,
    maxTurns = maxTurns,
    keepRecentTokens = keepRecentTokens,
)

val testUsage: Usage = Usage(inputTokens = 10, outputTokens = 5)
