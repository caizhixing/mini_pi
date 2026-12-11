package com.mini.pi.device

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AppContainer 依赖 android.content.Context，JVM 单测起不来；contract §4 V3-10 第一条
 * 要的「容器确实把设备工具集与设备 prompt 传给工厂」改由源码断言证明：装配路线只有一条，
 * 写错接线时这些字符串必然消失。工具集内容本身由 [DeviceToolSetTest] 覆盖。
 */
class AppContainerWiringTest {
    // AGP 单测的工作目录是该模块目录（Gradle Test 任务的 projectDir），不是仓库根。
    private val source: String = File(CONTAINER_PATH).readText()

    @Test
    fun containerRoutesToolsThroughFactory() {
        assertTrue(source.contains("DeviceToolSetFactory.create(workspace"))
    }

    @Test
    fun containerDoesNotUseJvmShell() {
        assertTrue(source.contains("shell = DeviceToolSet.DeviceShell"))
        assertFalse(source.contains("JvmShell("))
    }

    @Test
    fun containerUsesDevicePromptBuilder() {
        assertTrue(source.contains("promptBuilderFactory ="))
        assertTrue(source.contains("DevicePromptBuilder()"))
        assertFalse(source.contains("PicoPromptBuilder"))
    }

    @Test
    fun containerPassesEveryFrozenFactoryArgument() {
        assertEquals(ARGUMENTS, ARGUMENTS.filter { source.contains("$it =") })
    }

    private companion object {
        const val CONTAINER_PATH = "src/main/java/com/mini/pi/AppContainer.kt"

        // ChatEngineFactory.create 的 7 个参数顺序（V3-01 冻结），少传一个就编译不过，多在这里兜一层语义。
        val ARGUMENTS = listOf(
            "paths",
            "settingsStore",
            "parentScope",
            "workspace",
            "shell",
            "toolFactory",
            "promptBuilderFactory",
        )
    }
}
