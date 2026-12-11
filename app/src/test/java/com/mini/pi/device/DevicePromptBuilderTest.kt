package com.mini.pi.device

import com.mini.pi.core.EnvironmentInfo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * contract §4 V3-10 第三条：prompt 必须同时含「先观察再操作 / 优先高层工具 / 危险动作先确认 /
 * 不操作本 App 与权限弹窗」四句，按四个独立子串断言——只断一个关键词时，句子被合并或
 * 改写成同义短句都能蒙混过关。子串与 :shared `DevicePromptRules` 的措辞绑定：
 * 改措辞必须同步改这里，是故意的。
 */
class DevicePromptBuilderTest {
    private val environment = EnvironmentInfo(
        cwd = "/data/user/0/com.mini.pi/files/workspace",
        os = "Android 15",
        date = "2026-12-11",
    )

    @Test
    fun containsSafetyRules() = runTest {
        val prompt = DevicePromptBuilder().build(environment)

        assertTrue(prompt.contains("先观察再操作"))
        assertTrue(prompt.contains("优先走高层工具"))
        assertTrue(prompt.contains("app_launch"))
        assertTrue(prompt.contains("open_url"))
        assertTrue(prompt.contains("compose_"))
        assertTrue(prompt.contains("危险动作先确认"))
        assertTrue(prompt.contains("不操作本 App 与权限弹窗"))
    }

    @Test
    fun describesDeviceSurface() = runTest {
        val prompt = DevicePromptBuilder().build(environment)

        assertTrue(prompt.contains("Android 15"))
        assertTrue(prompt.contains(environment.cwd))
        assertFalse(prompt.contains("null"))
    }

    @Test
    fun carriesUserExtraInstructions() = runTest {
        val prompt = DevicePromptBuilder().build(environment.copy(extraInstructions = "  只回中文  "))

        assertTrue(prompt.contains("只回中文"))
        assertTrue(prompt.indexOf("只回中文") < prompt.indexOf("先观察再操作"))
    }

    @Test
    fun blankExtraInstructionsAreDropped() = runTest {
        val prompt = DevicePromptBuilder().build(environment.copy(extraInstructions = "   "))

        assertFalse(prompt.contains("用户补充指令"))
        assertTrue(prompt.contains("先观察再操作"))
    }

    @Test
    fun longExtraInstructionsCannotCrowdOutRules() = runTest {
        val prompt = DevicePromptBuilder().build(environment.copy(extraInstructions = FILLER.repeat(LONG_EXTRA)))

        assertFalse(prompt.contains(FILLER.repeat(MAX_EXTRA_INSTRUCTIONS_LENGTH + 1)))
        assertTrue(prompt.contains(FILLER.repeat(MAX_EXTRA_INSTRUCTIONS_LENGTH)))
        assertTrue(prompt.contains("不操作本 App 与权限弹窗"))
    }

    @Test
    fun rulesAreSeparatedIntoOwnSections() = runTest {
        val prompt = DevicePromptBuilder().build(environment)
        val sections = prompt.split("\n\n")

        assertEquals(DEVICE_HEADER_SECTIONS + RULE_SECTIONS, sections.size)
    }

    private companion object {
        const val DEVICE_HEADER_SECTIONS = 2
        const val RULE_SECTIONS = 5
        const val MAX_EXTRA_INSTRUCTIONS_LENGTH = 2_000
        const val LONG_EXTRA = 5_000
        const val FILLER = "x"
    }
}
