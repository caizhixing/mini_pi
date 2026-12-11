package com.mini.pi.core.support

import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.tool.AgentTool

class FakeTool(
    override val spec: ToolSpec,
    private val onExecute: suspend (ToolCall) -> ToolResult = { call -> ToolResult(call.id, call.name, "ok") },
) : AgentTool {
    val calls: MutableList<ToolCall> = mutableListOf()

    override suspend fun execute(call: ToolCall): ToolResult {
        calls += call
        return onExecute(call)
    }
}

fun fakeSpec(name: String, parametersJson: String = """{"type":"object","properties":{}}"""): ToolSpec =
    ToolSpec(name = name, label = name, description = "$name 测试工具", parametersJson = parametersJson)
