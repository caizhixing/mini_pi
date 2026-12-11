package com.mini.pi.device

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 计数递归直测 [UiTreeCounter]：`AccessibilityNodeInfo` 是 final + native 类，JVM 单测造不出真树，
 * 所以用 [UiNode] 假树覆盖（对应 M5：去掉子节点累加时 `nodeCount` 必须失败）。
 */
class AccessibilityTreeProbeTest {
    private val counter = UiTreeCounter()

    @Test
    fun nodeCount() {
        val root = FakeNode(FakeNode(FakeNode()), FakeNode(FakeNode()))

        assertEquals(5, counter.countReachable(root))
        assertEquals(5, AccessibilityTreeProbe(FakeNodeSource(root, connected = true)).nodeCount())
    }

    @Test
    fun emptyTreeHasNoChildren() {
        assertEquals(0, FakeNode().childCount)
        assertEquals(1, counter.countReachable(FakeNode()))
    }

    @Test
    fun nullRootCountsZero() {
        assertEquals(0, AccessibilityTreeProbe(FakeNodeSource(null, connected = true)).nodeCount())
        assertEquals(0, AccessibilityTreeProbe(FakeNodeSource(FakeNode(), connected = false)).nodeCount())
    }

    private class FakeNode(vararg children: UiNode) : UiNode {
        private val childNodes = children.toList()

        override val childCount: Int
            get() = childNodes.size

        override fun child(index: Int): UiNode? = childNodes.getOrNull(index)
    }

    private class FakeNodeSource(private val root: UiNode?, connected: Boolean) : UiNodeSource {
        override val connected: StateFlow<Boolean> = MutableStateFlow(connected)

        override fun countNodes(): Int {
            if (!connected.value) return 0
            return root?.let(UiTreeCounter()::countReachable) ?: 0
        }
    }
}
