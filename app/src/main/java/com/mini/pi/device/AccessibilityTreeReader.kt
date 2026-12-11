package com.mini.pi.device

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityNodeInfo
import com.mini.pi.shared.device.UiNode
import com.mini.pi.shared.device.UiTree

/**
 * 工具层只依赖这个接口：Android 的 `AccessibilityNodeInfo` 在 JVM 单测里造不出来，
 * 工具行为用假 [UiTreeReader] 覆盖；真机适配留在 [AccessibilityTreeReader]。
 */
fun interface UiTreeReader {
    fun readTree(): UiTree?
}

/**
 * `rootInActiveWindow` → [UiTree]（contract §4 V3-07 / FR-A A1）。
 * 连接断开、root 为 null、root 无包名都按「读不到」返回 null，由工具转成
 * `NO_ACCESSIBLE_NODES`，不在适配层抛异常。
 *
 * 读取上限是序列化上限 + 1：多读一个节点只用于让序列化器确认 `truncated=true`，
 * 超过 120 的子树不再遍历，避免大列表把主线程预算耗光（NFR-2 <300ms）。
 */
class AccessibilityTreeReader(
    private val connectionState: AccessibilityConnectionState,
    private val serviceProvider: () -> AccessibilityService? = { connectionState.currentService() },
) : UiTreeReader {
    override fun readTree(): UiTree? {
        if (!connectionState.isConnected) return null
        val service = serviceProvider() ?: return null
        val root = service.rootInActiveWindow ?: return null
        return try {
            val budget = ReadBudget()
            val node = readNode(root, depth = 0, budget = budget)
            UiTree(
                app = root.packageName?.toString(),
                screen = root.window?.title?.toString(),
                nodes = if (node == null) emptyList() else listOf(node),
            )
        } finally {
            recycle(root)
        }
    }

    private fun readNode(node: AccessibilityNodeInfo, depth: Int, budget: ReadBudget): UiNode? {
        if (!budget.take()) return null
        val children = if (depth >= MAX_DEPTH) emptyList() else readChildren(node, depth + 1, budget)
        return UiNode(
            role = node.className?.toString(),
            text = node.text?.toString(),
            desc = node.contentDescription?.toString(),
            viewId = node.viewIdResourceName,
            clickable = node.isClickable,
            editable = node.isEditable,
            scrollable = node.isScrollable,
            checked = node.isChecked,
            enabled = node.isEnabled,
            focused = node.isFocused,
            password = node.isPassword,
            children = children,
        )
    }

    private fun readChildren(node: AccessibilityNodeInfo, depth: Int, budget: ReadBudget): List<UiNode> {
        if (budget.exhausted) return emptyList()
        val children = mutableListOf<UiNode>()
        for (index in 0 until node.childCount) {
            if (budget.exhausted) break
            val child = node.getChild(index) ?: continue
            val converted = try {
                readNode(child, depth, budget)
            } finally {
                recycle(child)
            }
            if (converted != null) children += converted
        }
        return children
    }

    /**
     * API 33+ 起 `recycle()` 是 no-op，但 24–32 不调用会泄漏原生节点；minSdk 24 下必须保留。
     */
    @Suppress("DEPRECATION")
    private fun recycle(node: AccessibilityNodeInfo) {
        node.recycle()
    }

    private class ReadBudget(private var remaining: Int = MAX_READ_NODES) {
        val exhausted: Boolean
            get() = remaining <= 0

        fun take(): Boolean {
            if (remaining <= 0) return false
            remaining -= 1
            return true
        }
    }

    private companion object {
        const val MAX_DEPTH = 64
        const val MAX_READ_NODES = 121
    }
}
