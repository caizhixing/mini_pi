package com.mini.pi.shared.device

/**
 * 无障碍树的一层纯数据（contract §4 V3-07 / DECISIONS D39）。
 * 不含 bounds：本链路不做坐标点击，坐标只会诱导模型猜屏幕位置。
 * `ref` 由 [UiTreeSerializer] 在序列化时分配，不在输入树里；同一代树重复序列化稳定。
 */
data class UiNode(
    val role: String? = null,
    val text: String? = null,
    val desc: String? = null,
    val viewId: String? = null,
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val scrollable: Boolean = false,
    val checked: Boolean = false,
    val enabled: Boolean = true,
    val focused: Boolean = false,
    val password: Boolean = false,
    val children: List<UiNode> = emptyList(),
)

data class UiTree(
    val app: String? = null,
    val screen: String? = null,
    val nodes: List<UiNode> = emptyList(),
)
