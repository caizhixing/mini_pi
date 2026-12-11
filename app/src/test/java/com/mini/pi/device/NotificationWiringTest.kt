package com.mini.pi.device

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `NotificationController.showIdle` 是纯决策层与 Android 渲染的唯一接线点：权限查询结果必须真的
 * 传进 `NotificationPlan.idle`，且无权限时在 ensureChannels/渲染前早退。纯决策测试无法捕获
 * “把 `hasNotificationPermission(appContext)` 硬改成 `true`”这类接线变异，因此源码锚定整个函数体。
 */
class NotificationWiringTest {
    private val source: String = File(CONTROLLER_SOURCE).readText()

    @Test
    fun showIdleWiresPermissionIntoPlanAndExitsEarly() {
        val body = functionBody("fun showIdle(")
        val permission = body.indexOf("hasNotificationPermission(")
        val plan = body.indexOf("NotificationPlan.idle(")
        val ensure = body.indexOf("ensureChannels()")
        val notify = body.indexOf("manager.notify(")
        assertTrue("showIdle 必须查询通知权限", permission >= 0)
        assertTrue("权限查询必须传进决策函数", plan > permission)
        assertTrue("早退必须发生在渠道/渲染之前", ensure > plan)
        assertTrue(
            "无权限必须在 ensureChannels 前 return null",
            body.substring(plan, ensure).contains("?: return null"),
        )
        assertTrue("渲染只能发生在决策之后", notify > ensure)
    }

    private fun functionBody(signature: String): String {
        val lines = source.lines()
        val start = lines.indexOfFirst { it.contains(signature) }
        assertTrue("源码中找不到 $signature", start >= 0)
        val end = (start + 1 until lines.size).firstOrNull { lines[it].trim() == "}" }
        assertTrue("找不到 $signature 的函数体结束行", end != null)
        return lines.subList(start, (end ?: return "") + 1).joinToString("\n")
    }

    private companion object {
        const val CONTROLLER_SOURCE = "src/main/java/com/mini/pi/device/NotificationController.kt"
    }
}
