package com.mini.pi.device

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 源码文本守 [PicoAccessibilityService] 的三条转发：框架回调是 protected、override 不能降
 * 可见性，且 `AccessibilityService` 在 JVM 里不可实例化，运行时无法调用生产覆写，所以
 * "覆写改成空实现/不转发"这类变异只能靠本测试捕获。
 */
class ServiceWiringTest {
    private val source: String = File(SOURCE_PATH).readText()

    @Test
    fun onServiceConnectedForwardsToLifecycle() {
        assertForwards(CONNECTED_OVERRIDE, LIFECYCLE_CONNECT_CALL)
    }

    @Test
    fun onInterruptForwardsToLifecycle() {
        assertForwards(INTERRUPT_OVERRIDE, LIFECYCLE_INTERRUPT_CALL)
    }

    @Test
    fun onDestroyForwardsToLifecycle() {
        assertForwards(DESTROY_OVERRIDE, LIFECYCLE_DESTROY_CALL)
    }

    private fun assertForwards(overrideSignature: String, expectedCall: String) {
        val start = source.indexOf(overrideSignature)
        assertTrue("缺少覆写: $overrideSignature", start >= 0)
        val body = source.substring(start, minOf(source.length, start + FORWARD_WINDOW_CHARS))
        assertTrue("${overrideSignature} 未转发到 $expectedCall", body.contains(expectedCall))
    }

    private companion object {
        const val SOURCE_PATH = "src/main/java/com/mini/pi/device/PicoAccessibilityService.kt"
        const val FORWARD_WINDOW_CHARS = 160
        const val CONNECTED_OVERRIDE = "override fun onServiceConnected()"
        const val INTERRUPT_OVERRIDE = "override fun onInterrupt()"
        const val DESTROY_OVERRIDE = "override fun onDestroy()"
        const val LIFECYCLE_CONNECT_CALL = "lifecycle.onServiceConnected(this)"
        const val LIFECYCLE_INTERRUPT_CALL = "lifecycle.onInterrupt(this)"
        const val LIFECYCLE_DESTROY_CALL = "lifecycle.onDestroy(this)"
    }
}
