package com.mini.pi.core

import com.mini.pi.core.compact.PicoCompactor
import com.mini.pi.core.session.JsonlSessionStore
import com.mini.pi.core.support.FakeClock
import com.mini.pi.core.support.FakeLlmProvider
import com.mini.pi.core.support.FakeShell
import com.mini.pi.core.support.FakeTool
import com.mini.pi.core.support.RecordingConfirmationGate
import com.mini.pi.core.support.TempWorkspace
import com.mini.pi.core.support.allowingGate
import com.mini.pi.core.support.callTurn
import com.mini.pi.core.support.collectAgentEvents
import com.mini.pi.core.support.createAgent
import com.mini.pi.core.support.fakeSpec
import com.mini.pi.core.support.testConfig
import com.mini.pi.core.support.textTurn
import com.mini.pi.core.support.toolCall
import com.mini.pi.core.tool.AgentLoopHooks
import com.mini.pi.core.tool.BashTool
import com.mini.pi.core.tool.BeforeToolCallResult
import com.mini.pi.core.tool.EditTool
import com.mini.pi.core.tool.ReadTool
import com.mini.pi.core.tool.WriteTool
import com.mini.pi.core.tool.executeValidated
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ScenarioTest {
    @Test
    fun `单轮对话读取并修改文件后正常收尾`() = runTest {
        TempWorkspace("scenario-single-turn").use { temp ->
            temp.workspace.writeText("notes.txt", "hello world\n")
            val provider = FakeLlmProvider(
                listOf(
                    callTurn(toolCall("read", """{"path":"notes.txt"}""", id = "call-read")),
                    callTurn(
                        toolCall(
                            "edit",
                            """{"path":"notes.txt","oldText":"world","newText":"pico"}""",
                            id = "call-edit",
                        ),
                    ),
                    textTurn("已把 notes.txt 中的 world 改为 pico。"),
                ),
            )
            val agent = createAgent(
                provider,
                this,
                tools = listOf(ReadTool(temp.workspace), EditTool(temp.workspace)),
            )
            val events = collectAgentEvents(agent)

            agent.prompt("把 notes.txt 里的 world 改成 pico").join()

            val state = agent.state.value
            assertEquals(6, state.messages.size)
            assertEquals(3, state.turnCount)
            assertEquals(StopReason.STOP, state.lastStopReason)
            assertEquals("hello pico\n", temp.workspace.readText("notes.txt"))
            assertEquals(1, events.count { it is AgentEvent.AgentEnd })
            val toolEnds = events.filterIsInstance<AgentEvent.ToolExecutionEnd>()
            assertEquals(2, toolEnds.size)
            assertTrue(toolEnds.none { it.result.isError })
        }
    }

    @Test
    fun `bash 工具失败后 agent 依据错误信息自愈`() = runTest {
        TempWorkspace("scenario-self-heal").use { temp ->
            var runs = 0
            val shell = FakeShell { command ->
                runs += 1
                if (runs == 1) {
                    ShellResult(
                        command = command,
                        stdout = "",
                        stderr = "command timed out",
                        exitCode = 1,
                        timedOut = true,
                    )
                } else {
                    ShellResult(command = command, stdout = "BUILD SUCCESSFUL", stderr = "", exitCode = 0)
                }
            }
            val provider = FakeLlmProvider(
                listOf(
                    callTurn(toolCall("bash", """{"command":"run-tests"}""", id = "call-bash-1")),
                    callTurn(toolCall("bash", """{"command":"run-tests"}""", id = "call-bash-2")),
                    textTurn("测试已修复并通过。"),
                ),
            )
            val agent = createAgent(
                provider,
                this,
                tools = listOf(BashTool(shell, allowingGate())),
                config = testConfig(maxTurns = 8),
            )
            val events = collectAgentEvents(agent)

            agent.prompt("运行测试并修复失败").join()

            assertEquals(2, shell.invocations.size)
            val state = agent.state.value
            assertEquals(3, state.turnCount)
            assertEquals(StopReason.STOP, state.lastStopReason)
            val toolResults = state.messages.filter { it.role == MessageRole.TOOL }
            assertEquals(2, toolResults.size)
            assertTrue(toolResults[0].isError)
            assertTrue(toolResults[0].content.contains("退出码：1"))
            assertFalse(toolResults[1].isError)
            assertTrue(toolResults[1].content.contains("BUILD SUCCESSFUL"))
            assertTrue(events.none { it is AgentEvent.Failure })
        }
    }

    @Test
    fun `压缩后保留早期关键信息并继续工作`() = runTest {
        TempWorkspace("scenario-compaction").use { temp ->
            temp.workspace.writeText(
                "a.kt",
                "// alpha 早期模块\n" + "A".repeat(4_800) + "\nEND-A\n",
            )
            temp.workspace.writeText(
                "b.kt",
                "// beta 待编辑模块\n" + "B".repeat(4_800) + "\nEND-B\n",
            )
            val summary = """
                ## 目标
                查看 a.kt 与 b.kt。
                ## 已完成
                已读取 a.kt 与 b.kt。
                ## 关键发现
                a.kt 内容包含 END-A。
                ## 当前状态
                b.kt 尚未编辑。
                ## 下一步
                把 b.kt 中的 beta 改为 gamma。
            """.trimIndent()
            val provider = FakeLlmProvider(
                listOf(
                    callTurn(toolCall("read", """{"path":"a.kt"}""", id = "call-a")),
                    callTurn(toolCall("read", """{"path":"b.kt"}""", id = "call-b")),
                    textTurn(summary),
                    callTurn(
                        toolCall(
                            "edit",
                            """{"path":"b.kt","oldText":"beta","newText":"gamma"}""",
                            id = "call-edit",
                        ),
                    ),
                    textTurn("已完成编辑。"),
                ),
            )
            val config = testConfig(maxTurns = 8, contextWindow = 2_600, keepRecentTokens = 600)
            val agent = createAgent(
                provider,
                this,
                tools = listOf(ReadTool(temp.workspace), EditTool(temp.workspace)),
                compactor = PicoCompactor(provider, config.model),
                config = config,
            )
            val events = collectAgentEvents(agent)

            agent.prompt("先记住 a.kt 的关键信息，再编辑 b.kt").join()

            assertEquals(5, provider.requests.size)
            assertEquals(MessageRole.SYSTEM, provider.requests[2].messages.first().role)
            val compacted = provider.requests[3].messages
            assertTrue("压缩后请求不能只剩摘要", compacted.size > 1)
            assertEquals(MessageRole.USER, compacted[0].role)
            assertTrue(compacted[0].content.contains("结构化摘要"))
            assertTrue(compacted[0].content.contains("END-A"))
            assertEquals(MessageRole.ASSISTANT, compacted[1].role)
            assertTrue(
                compacted[1].toolCalls.any { it.name == "read" && it.argumentsJson.contains("b.kt") },
            )
            assertEquals(MessageRole.TOOL, compacted[2].role)
            assertEquals("read", compacted[2].toolName)
            assertTrue("锚点之后的近期原文必须保留", compacted[2].content.contains("END-B"))
            assertEquals(1, events.count { it is AgentEvent.Compaction })
            val state = agent.state.value
            assertEquals(4, state.turnCount)
            assertEquals(StopReason.STOP, state.lastStopReason)
            val edited = temp.workspace.readText("b.kt")
            assertTrue(edited.contains("gamma"))
            assertFalse(edited.contains("beta 待编辑"))
        }
    }

    @Test
    fun `中断后未完成的工具调用写入会话并可恢复`() = runTest {
        val sessionsDir = Files.createTempDirectory("scenario-resume").toFile()
        try {
            TempWorkspace("scenario-resume").use { temp ->
                val started = CompletableDeferred<Unit>()
                val slowTool = FakeTool(fakeSpec("slow")) {
                    started.complete(Unit)
                    awaitCancellation()
                }
                val provider = FakeLlmProvider(listOf(callTurn(toolCall("slow", "{}"))))
                val store = JsonlSessionStore.create(
                    sessionsDir,
                    temp.root.absolutePath,
                    "fake-model",
                    FakeClock(),
                )
                val agent = createAgent(provider, this, tools = listOf(slowTool), session = store)

                val job = agent.prompt("执行慢命令")
                started.await()
                agent.abort()
                job.join()

                val interrupted = agent.state.value.messages
                assertEquals(
                    listOf(MessageRole.USER, MessageRole.ASSISTANT, MessageRole.TOOL),
                    interrupted.map { it.role },
                )
                assertEquals(StopReason.ABORTED, agent.state.value.lastStopReason)
                assertTrue(interrupted.last().isError)
                assertTrue(interrupted.last().content.contains("Operation aborted"))

                val file = File(
                    JsonlSessionStore.directoryFor(sessionsDir, temp.root.absolutePath),
                    "${store.sessionId}.jsonl",
                )
                assertTrue(file.isFile)
                val resumed = JsonlSessionStore.open(file, FakeClock()).messages()
                assertEquals(interrupted.map { it.role }, resumed.map { it.role })
                assertEquals(interrupted.drop(1).map { it.content }, resumed.drop(1).map { it.content })
                assertEquals(interrupted.last().toolCallId, resumed.last().toolCallId)
            }
        } finally {
            sessionsDir.deleteRecursively()
        }
    }

    @Test
    fun `越界路径的读写均被拒绝且不触碰工作区外文件`() = runTest {
        TempWorkspace("scenario-boundary").use { temp ->
            val outside = File(temp.root.parentFile, "escape-${temp.root.name}.txt")

            val readResult = ReadTool(temp.workspace).executeValidated(
                toolCall("read", """{"path":"../${outside.name}"}"""),
            )
            val writeResult = WriteTool(temp.workspace).executeValidated(
                toolCall("write", """{"path":"../${outside.name}","content":"越界写入"}"""),
            )

            assertTrue(readResult.isError)
            assertTrue(readResult.content.contains("路径被拒绝"))
            assertTrue(writeResult.isError)
            assertTrue(writeResult.content.contains("路径被拒绝"))
            assertFalse(outside.exists())
        }
    }

    @Test
    fun `危险命令复核被拒后不执行并返回错误`() = runTest {
        TempWorkspace("scenario-confirm").use { temp ->
            val shell = FakeShell()
            val gate = RecordingConfirmationGate(ConfirmationDecision.DENY)
            val bash = BashTool(shell, gate)

            val denied = bash.executeValidated(
                toolCall("bash", """{"command":"rm -rf build"}"""),
            )

            assertTrue(denied.isError)
            assertTrue(denied.content.contains("用户拒绝执行"))
            assertEquals(1, gate.requests.size)
            assertTrue(shell.invocations.isEmpty())

            val readOnly = bash.executeValidated(toolCall("bash", """{"command":"ls"}"""))

            assertFalse(readOnly.isError)
            assertEquals(1, gate.requests.size)
            assertEquals(1, shell.invocations.size)
        }
    }

    @Test
    fun `hooks 拦截工具调用后模型收到拒绝原因并收尾`() = runTest {
        TempWorkspace("scenario-hooks").use { temp ->
            val shell = FakeShell()
            val provider = FakeLlmProvider(
                listOf(
                    callTurn(toolCall("bash", """{"command":"run-tests"}""", id = "call-bash")),
                    textTurn("已改为不执行命令。"),
                ),
            )
            val hooks = AgentLoopHooks(beforeToolCall = { _, _ -> BeforeToolCallResult.Block("需要用户确认") })
            val loop = AgentLoop(
                config = testConfig(),
                provider = provider,
                tools = listOf(BashTool(shell, allowingGate())),
                hooks = hooks,
            )
            val events = mutableListOf<AgentEvent>()

            val result = loop.run(
                context = emptyList(),
                newMessages = listOf(ChatMessage.user("执行测试")),
                emit = { events += it },
            )

            assertTrue(shell.invocations.isEmpty())
            assertEquals(2, result.turns)
            val lastToolResult = result.messages.last { it.role == MessageRole.TOOL }
            assertTrue(lastToolResult.isError)
            assertTrue(lastToolResult.content.contains("需要用户确认"))
            assertEquals(StopReason.STOP, result.messages.last { it.role == MessageRole.ASSISTANT }.stopReason)
            assertEquals(1, events.count { it is AgentEvent.AgentEnd })
        }
    }
}
