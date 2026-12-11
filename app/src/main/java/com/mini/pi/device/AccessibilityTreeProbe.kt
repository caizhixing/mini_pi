package com.mini.pi.device

import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.StateFlow

interface UiNodeSource {
    val connected: StateFlow<Boolean>

    fun countNodes(): Int
}

class AccessibilityTreeProbe(private val source: UiNodeSource) {
    fun nodeCount(): Int = source.countNodes()
}

/**
 * `rootInActiveWindow` 在锁屏、系统弹窗、FLAG_SECURE/自绘界面下返回 null 或空树，
 * 属于常态而非错误：一律按 0 个节点上报，让观察链路能给出"读不到"而不是崩溃。
 */
class AccessibilityNodeSource(
    private val connectionState: AccessibilityConnectionState,
    private val rootReader: () -> AccessibilityNodeInfo?,
) : UiNodeSource {
    override val connected: StateFlow<Boolean> = connectionState.connected

    override fun countNodes(): Int {
        if (!connectionState.isConnected) return 0
        val root = rootReader() ?: return 0
        return try {
            countReachable(root)
        } finally {
            root.recycle()
        }
    }

    private fun countReachable(node: AccessibilityNodeInfo): Int {
        var total = 1
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            try {
                total += countReachable(child)
            } finally {
                child.recycle()
            }
        }
        return total
    }
}
