package com.mini.pi.device

import android.accessibilityservice.AccessibilityService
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
 * 属于常态而非错误：一律按 0 个节点上报，让观察链路能报"读不到"而不是崩溃。
 */
class AccessibilityNodeSource(
    private val connectionState: AccessibilityConnectionState,
    private val counter: UiTreeCounter = UiTreeCounter(),
) : UiNodeSource {
    override val connected: StateFlow<Boolean> = connectionState.connected

    private var service: AccessibilityService? = null

    fun attach(accessibilityService: AccessibilityService) {
        service = accessibilityService
    }

    override fun countNodes(): Int {
        if (!connectionState.isConnected) return 0
        val root = service?.rootInActiveWindow ?: return 0
        return try {
            counter.countReachable(AndroidUiNode(root))
        } finally {
            root.recycle()
        }
    }

    private class AndroidUiNode(
        private val node: AccessibilityNodeInfo,
        private val depth: Int = 0,
    ) : UiNode {
        private val children: List<UiNode?> by lazy {
            if (depth >= MAX_DEPTH) return@lazy emptyList()
            (0 until node.childCount).map { index -> node.getChild(index)?.let { AndroidUiNode(it, depth + 1) } }
        }

        override val childCount: Int
            get() = children.size

        override fun child(index: Int): UiNode? = children.getOrNull(index)
    }

    private companion object {
        const val MAX_DEPTH = 64
    }
}

/**
 * 计数树的纯逻辑面：`AccessibilityNodeInfo` 在 JVM 单测里是 final 且 native，
 * 递归计数必须在 [UiNode] 上跑，Android 适配只把节点读成子节点。
 */
interface UiNode {
    val childCount: Int

    fun child(index: Int): UiNode?
}

class UiTreeCounter {
    fun countReachable(root: UiNode): Int = 1 + (0 until root.childCount).sumOf { index ->
        root.child(index)?.let(::countReachable) ?: 0
    }
}



