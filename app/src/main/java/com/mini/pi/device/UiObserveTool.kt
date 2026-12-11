package com.mini.pi.device

import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityNeed
import com.mini.pi.shared.device.CapabilityView
import com.mini.pi.shared.device.DeviceToolErrorCode
import com.mini.pi.shared.device.DeviceToolFailure
import com.mini.pi.shared.device.DeviceToolName
import com.mini.pi.shared.device.DeviceToolResults
import com.mini.pi.shared.device.UiTreeSerializer
import com.mini.pi.shared.device.needFor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object UiToolSpecs {
    val observe: ToolSpec = ToolSpec(
        name = DeviceToolName.UI_OBSERVE.toolName,
        label = "观察界面",
        description = "读取当前前台界面的无障碍树，返回 app/screen/nodes/truncated 的 JSON。" +
            "只读，不截图、不 OCR、不返回坐标。节点上限 120，password 节点的文本被掩码。",
        parametersJson = """{"type":"object","properties":{},"additionalProperties":false}""",
    )

    val wait: ToolSpec = ToolSpec(
        name = DeviceToolName.UI_WAIT.toolName,
        label = "等待界面",
        description = "轮询当前界面直到 textContains（节点 text/desc 包含）或 packageIs（前台包名等于）满足，" +
            "然后返回与 ui_observe 相同的树。timeoutMs 默认 5000，上限 30000；超时返回 TIMEOUT。",
        parametersJson = """{"type":"object","properties":{""" +
            """"textContains":{"type":"string","minLength":1,"maxLength":200},""" +
            """"packageIs":{"type":"string","minLength":1,"maxLength":256},""" +
            """"timeoutMs":{"type":"integer","minimum":1,"maximum":30000}},""" +
            """"additionalProperties":false}""",
    )
}

/**
 * `ui_observe`（contract §4 V3-07）：读当前活动窗口的无障碍树并序列化。
 * 缺能力在能力门返回 `NEEDS_PERMISSION`；无 root 返回 `NO_ACCESSIBLE_NODES`，不抛异常（FR-A A1/A4）。
 *
 * 每次成功观察前 `invalidate()`：旧 ref 属于旧树，V3-08 的 `ui_act` 必须拿到新树上的 ref 才能操作。
 * `readTree` 与 `serialize` 在 [treeDispatcher] 上执行，不占调用方（AppContainer 主线程）的帧预算（NFR-2）。
 */
class UiObserveTool(
    private val reader: UiTreeReader,
    private val capabilities: CapabilityView,
    private val serializer: UiTreeSerializer,
    override val spec: ToolSpec = UiToolSpecs.observe,
    private val treeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : AgentTool {
    override suspend fun execute(call: ToolCall): ToolResult {
        if (!call.argumentsJson.trim().contentEquals(EMPTY_ARGUMENTS)) {
            return DeviceToolResults.failure(
                call,
                DeviceToolFailure(DeviceToolErrorCode.INVALID_ARGUMENT, "参数校验失败：argumentsJson 必须是空 JSON 对象"),
            )
        }
        val need = capabilities.needFor(Capability.ACCESSIBILITY_OBSERVE)
            ?: CapabilityNeed.Missing(Capability.ACCESSIBILITY_OBSERVE)
        if (need != CapabilityNeed.None) {
            return DeviceToolResults.needsPermission(
                call = call,
                capability = Capability.ACCESSIBILITY_OBSERVE,
                detail = "需要无障碍服务读取当前界面（D39：只读无障碍树，不截图/OCR）",
                ineffective = need is CapabilityNeed.Ineffective,
            )
        }
        val tree = withContext(treeDispatcher) { reader.readTree() } ?: return DeviceToolResults.failure(
            call,
            DeviceToolFailure(
                DeviceToolErrorCode.NO_ACCESSIBLE_NODES,
                "当前没有可读的无障碍节点：无障碍服务未连接，或当前窗口没有暴露 root。" +
                    "请在系统设置中确认无障碍授权后重试。",
            ),
        )
        val payload = withContext(treeDispatcher) {
            serializer.invalidate()
            serializer.serialize(tree)
        }
        return DeviceToolResults.success(call, payload)
    }

    private companion object {
        const val EMPTY_ARGUMENTS = "{}"
    }
}
