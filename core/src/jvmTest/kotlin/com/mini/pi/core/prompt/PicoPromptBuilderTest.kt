package com.mini.pi.core.prompt

import com.mini.pi.core.EnvironmentInfo
import com.mini.pi.core.support.TempWorkspace
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PicoPromptBuilderTest {
    private fun environment(
        gitStatus: String? = null,
        extraInstructions: String? = null,
    ): EnvironmentInfo = EnvironmentInfo(
        cwd = "/tmp/project",
        os = "Windows 11",
        date = "2026-12-11",
        gitStatus = gitStatus,
        extraInstructions = extraInstructions,
    )

    private suspend fun build(workspace: TempWorkspace, environment: EnvironmentInfo): String =
        PicoPromptBuilder(workspace.workspace, environment).build(environment)

    @Test
    fun `提示词包含固定的五个段落`() = runTest {
        TempWorkspace("prompt-sections").use { temp ->
            val prompt = build(temp, environment())
            listOf("## 角色", "## 工具", "## 规则", "## 环境", "## 项目指令").forEach { section ->
                assertTrue("缺少段落 $section", prompt.contains(section))
            }
        }
    }

    @Test
    fun `环境段落渲染 cwd os date 与 git 状态`() = runTest {
        TempWorkspace("prompt-environment").use { temp ->
            val prompt = build(temp, environment(gitStatus = "M src/Main.kt"))
            assertTrue(prompt.contains("cwd: /tmp/project"))
            assertTrue(prompt.contains("os: Windows 11"))
            assertTrue(prompt.contains("date: 2026-12-11"))
            assertTrue(prompt.contains("git:"))
            assertTrue(prompt.contains("M src/Main.kt"))
        }
    }

    @Test
    fun `无 git 状态时不输出 git 段落`() = runTest {
        TempWorkspace("prompt-no-git").use { temp ->
            val prompt = build(temp, environment())
            assertFalse(prompt.contains("git:"))
        }
    }

    @Test
    fun `注入工作区 AGENTS 文件内容与来源路径`() = runTest {
        TempWorkspace("prompt-agents").use { temp ->
            temp.workspace.writeText("AGENTS.md", "# 项目规则\n- 只跑 jvmTest")
            val prompt = build(temp, environment())
            assertTrue(prompt.contains("来源: ${temp.workspace.rootPath}/AGENTS.md"))
            assertTrue(prompt.contains("# 项目规则"))
            assertTrue(prompt.contains("- 只跑 jvmTest"))
        }
    }

    @Test
    fun `没有 AGENTS 文件时输出占位说明`() = runTest {
        TempWorkspace("prompt-placeholder").use { temp ->
            val prompt = build(temp, environment())
            assertTrue(prompt.contains("（工作区根目录没有 AGENTS.md）"))
        }
    }

    @Test
    fun `附加指令拼接到项目指令之后`() = runTest {
        TempWorkspace("prompt-extra").use { temp ->
            val prompt = build(temp, environment(extraInstructions = "优先用中文回答"))
            assertTrue(prompt.contains("## 附加指令"))
            assertTrue(prompt.contains("优先用中文回答"))
            assertTrue(prompt.indexOf("## 项目指令") < prompt.indexOf("## 附加指令"))
        }
    }

    @Test
    fun `超长 AGENTS 文件仍返回完整内容`() = runTest {
        TempWorkspace("prompt-long-agents").use { temp ->
            temp.workspace.writeText("AGENTS.md", "x".repeat(20_000) + "\nEND-OF-AGENTS")
            val prompt = build(temp, environment())
            assertTrue(prompt.contains("END-OF-AGENTS"))
            assertTrue(prompt.length > 20_000)
        }
    }
}
