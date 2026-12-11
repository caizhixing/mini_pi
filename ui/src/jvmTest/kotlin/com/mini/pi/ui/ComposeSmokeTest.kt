package com.mini.pi.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.MessageRole
import com.mini.pi.core.SessionSummary
import com.mini.pi.core.ToolCall
import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.ThemeMode
import com.mini.pi.ui.chat.ChatActions
import com.mini.pi.ui.chat.ChatUiState
import com.mini.pi.ui.chat.ToolExecutionUi
import com.mini.pi.ui.settings.SettingsScreen
import com.mini.pi.ui.theme.MiniPiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ComposeSmokeTest {

    @Test
    fun chatContentComposesWithoutEngineAtDesktopWidth() {
        val image = render(1280, 820) {
            MiniPiAppContent(state = sampleState(ThemeMode.DARK), actions = noopActions())
        }
        assertEquals(1280, image.width)
        assertTrue(image.height > 0)
    }

    @Test
    fun chatContentComposesAtCompactWidth() {
        val image = render(390, 844) {
            MiniPiAppContent(state = sampleState(ThemeMode.DARK), actions = noopActions())
        }
        assertEquals(390, image.width)
    }

    @Test
    fun settingsRouteComposesForUnconfiguredState() {
        val engineSettings = AppSettings(themeMode = ThemeMode.LIGHT)
        val image = render(1024, 768) {
            MiniPiTheme(themeMode = engineSettings.themeMode) {
                SettingsScreen(settings = engineSettings, onSave = { _, _ -> }, onBack = {})
            }
        }
        assertEquals(1024, image.width)
    }

    @Test
    fun designScreenshotsAreGeneratedNextToUiSpec() {
        val dir = screenshotsDirectory()
        Files.createDirectories(dir.toPath())
        val now = System.currentTimeMillis()
        val states = listOf(
            Screenshot("01-chat-expanded-dark.png", 1280, 820, ThemeMode.DARK) {
                MiniPiAppContent(state = sampleState(ThemeMode.DARK, now), actions = noopActions())
            },
            Screenshot("02-chat-expanded-light.png", 1280, 820, ThemeMode.LIGHT) {
                MiniPiAppContent(state = sampleState(ThemeMode.LIGHT, now), actions = noopActions())
            },
            Screenshot("03-chat-compact-dark.png", 390, 844, ThemeMode.DARK) {
                MiniPiAppContent(state = sampleState(ThemeMode.DARK, now), actions = noopActions())
            },
            Screenshot("04-tools-dark.png", 1280, 820, ThemeMode.DARK) {
                MiniPiAppContent(state = toolState(now), actions = noopActions())
            },
            Screenshot("05-settings-light.png", 1280, 820, ThemeMode.LIGHT) {
                SettingsScreen(
                    settings = AppSettings(themeMode = ThemeMode.LIGHT),
                    onSave = { _, _ -> },
                    onBack = {},
                )
            },
            Screenshot("06-confirmation-dark.png", 1280, 820, ThemeMode.DARK) {
                MiniPiAppContent(state = confirmationState(now), actions = noopActions())
            },
            Screenshot("07-session-list-dark.png", 1280, 820, ThemeMode.DARK) {
                MiniPiAppContent(state = sessionState(now), actions = noopActions())
            },
            Screenshot("08-empty-configured-dark.png", 390, 844, ThemeMode.DARK) {
                MiniPiAppContent(
                    state = ChatUiState(
                        initialized = true,
                        isConfigured = true,
                        settings = AppSettings(apiKey = "test-key", themeMode = ThemeMode.DARK),
                    ),
                    actions = noopActions(),
                )
            },
        )
        for (screenshot in states) {
            val image = render(screenshot.width, screenshot.height, screenshot.theme, screenshot.content)
            val bytes = image.encodeToData()?.bytes ?: error("${screenshot.fileName} 编码失败")
            val target = File(dir, screenshot.fileName)
            Files.write(target.toPath(), bytes)
            assertTrue("${screenshot.fileName} 未生成", target.isFile && target.length() > 1_000L)
        }
        assertEquals(8, states.size)
    }

    private fun render(width: Int, height: Int, content: @androidx.compose.runtime.Composable () -> Unit) =
        render(width, height, ThemeMode.DARK, content)

    private fun render(
        width: Int,
        height: Int,
        theme: ThemeMode,
        content: @androidx.compose.runtime.Composable () -> Unit,
    ) = screenshotImage(width, height) {
        MiniPiTheme(themeMode = theme) { content() }
    }

    private fun screenshotImage(width: Int, height: Int, content: @androidx.compose.runtime.Composable () -> Unit) =
        ImageComposeScene(width = width, height = height, density = Density(1f), content = content).let { scene ->
            try {
                scene.render()
            } finally {
                scene.close()
            }
        }

    private fun screenshotsDirectory(): File {
        var current: File? = File("").absoluteFile
        while (current != null) {
            if (File(current, "settings.gradle.kts").isFile) {
                return File(current, "docs/design/screenshots")
            }
            current = current.parentFile
        }
        return File("../docs/design/screenshots").absoluteFile
    }

    private fun sampleState(themeMode: ThemeMode, now: Long = System.currentTimeMillis()): ChatUiState = ChatUiState(
        initialized = true,
        isConfigured = true,
        messages = sampleMessages(now),
        settings = AppSettings(apiKey = "test-key", themeMode = themeMode),
        sessions = sampleSessions(now),
        currentSessionId = "session-1",
        contextTokens = 42_500,
        totalCostUsd = 0.012,
        turnCount = 3,
    )

    private fun toolState(now: Long): ChatUiState = sampleState(ThemeMode.DARK, now).copy(
        messages = emptyList(),
        liveTools = listOf(
            ToolExecutionUi(
                toolCallId = "live-1",
                toolName = "read",
                argumentsJson = "{\"path\":\"README.md\"}",
                isPending = false,
                output = "# mini_pi\n\nKMP 聊天客户端。",
            ),
            ToolExecutionUi(
                toolCallId = "live-2",
                toolName = "bash",
                argumentsJson = "{\"command\":\"./gradlew :ui:jvmTest\"}",
                isPending = true,
            ),
            ToolExecutionUi(
                toolCallId = "live-3",
                toolName = "bash",
                argumentsJson = "{\"command\":\"git status\"}",
                isPending = false,
                output = "fatal: not a git repository",
                isError = true,
            ),
        ),
    )

    private fun confirmationState(now: Long): ChatUiState = sampleState(ThemeMode.DARK, now).copy(
        confirmations = listOf(
            ConfirmationRequest(
                id = "confirm-1",
                command = "git push origin feat/issue-24",
                reason = "该命令会向远端推送提交，需要确认。",
            ),
        ),
    )

    private fun sessionState(now: Long): ChatUiState = sampleState(ThemeMode.DARK, now).copy(
        sessions = sampleSessions(now),
    )

    private fun sampleMessages(now: Long): List<ChatMessage> = listOf(
        ChatMessage(
            role = MessageRole.USER,
            content = "帮我确认项目结构和构建任务。",
            createdAt = now - 300_000L,
        ),
        ChatMessage(
            role = MessageRole.ASSISTANT,
            content = "我先查看目录与 Gradle 配置。\n\n```kotlin\nfun main() = println(\"mini_pi\")\n```",
            toolCalls = listOf(
                ToolCall(id = "call-1", name = "bash", argumentsJson = "{\"command\":\"ls -la\"}"),
            ),
            createdAt = now - 240_000L,
        ),
        ChatMessage(
            role = MessageRole.TOOL,
            content = "src\nui\nshared\nbuild.gradle.kts",
            toolCallId = "call-1",
            toolName = "bash",
            createdAt = now - 230_000L,
        ),
        ChatMessage(
            role = MessageRole.ASSISTANT,
            content = "项目包含 :core、:ui、:shared 三个模块，构建任务正常。",
            createdAt = now - 200_000L,
        ),
    )

    private fun sampleSessions(now: Long): List<SessionSummary> = listOf(
        "重构 :ui 主题 token" to 60_000L,
        "排查 Compose 预览崩溃" to 3_600_000L,
        "确认两阶段决策交互" to 26 * 3_600_000L,
        "整理响应式断点" to 72 * 3_600_000L,
    ).mapIndexed { index, (title, offset) ->
        SessionSummary(
            id = "session-${index + 1}",
            filePath = "sessions/session-${index + 1}.jsonl",
            createdAt = now - offset,
            model = "deepseek-chat",
            cwd = "E:/demo/mini_pi",
            messageCount = (index + 1) * 4,
            title = title,
        )
    }

    private fun noopActions(): ChatActions = ChatActions(
        onInputChange = {},
        onSend = {},
        onAbort = {},
        onNewSession = {},
        onOpenSession = {},
        onResolveConfirmation = { _, _ -> },
        onSaveSettings = { _, _ -> },
        onRefreshSessions = {},
        onOpenSettings = {},
    )

    private class Screenshot(
        val fileName: String,
        val width: Int,
        val height: Int,
        val theme: ThemeMode,
        val content: @androidx.compose.runtime.Composable () -> Unit,
    )
}
