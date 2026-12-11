package com.mini.pi.core.tool

import com.mini.pi.core.support.FakeShell
import com.mini.pi.core.support.TempWorkspace
import com.mini.pi.core.support.allowingGate
import com.mini.pi.core.support.toolCall
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ToolValidationTest {
    private lateinit var temp: TempWorkspace

    @Before
    fun setUp() {
        temp = TempWorkspace("pico-validate")
    }

    @After
    fun tearDown() {
        temp.close()
    }

    @Test
    fun rejectsMissingRequiredFields() = runBlocking {
        val cases: List<Pair<AgentTool, String>> = listOf(
            ReadTool(temp.workspace) to """{}""",
            WriteTool(temp.workspace) to """{"path":"a.txt"}""",
            EditTool(temp.workspace) to """{"path":"a.txt","oldText":"a"}""",
            BashTool(FakeShell(), allowingGate()) to """{}""",
        )

        for ((tool, args) in cases) {
            val result = tool.executeValidated(toolCall(tool.spec.name, args))
            assertTrue(result.isError)
            assertTrue(result.content.contains("校验失败"))
        }
    }

    @Test
    fun rejectsWrongArgumentType() = runBlocking {
        val tool = ReadTool(temp.workspace)

        val result = tool.executeValidated(toolCall("read", """{"path":42}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("必须是字符串"))
    }

    @Test
    fun invalidJsonArgumentsAreRejected() = runBlocking {
        val tool = ReadTool(temp.workspace)

        val result = tool.executeValidated(toolCall("read", """{oops"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("合法 JSON"))
    }

    @Test
    fun validationFailureProducesNoSideEffect() = runBlocking {
        val tool = WriteTool(temp.workspace)

        val result = tool.executeValidated(toolCall("write", """{"path":"side.txt"}"""))

        assertTrue(result.isError)
        assertFalse(File(temp.root, "side.txt").exists())
    }

    @Test
    fun unknownExtraFieldsAreIgnored() = runBlocking {
        val tool = WriteTool(temp.workspace)

        val result = tool.executeValidated(
            toolCall("write", """{"path":"extra.txt","content":"data","unknown":true}"""),
        )

        assertFalse(result.isError)
        assertEquals("data", temp.root.resolve("extra.txt").readText())
    }

    @Test
    fun defaultToolsAssemblesFiveNamedTools() {
        val tools = DefaultTools.create(temp.workspace, FakeShell(), allowingGate())

        assertEquals(5, tools.size)
        assertEquals(setOf("read", "write", "edit", "bash", "ls"), tools.map { it.spec.name }.toSet())
    }

    @Test
    fun schemaParameterJsonIsValidJson() {
        val tools = DefaultTools.create(temp.workspace, FakeShell(), allowingGate())

        for (tool in tools) {
            val schema = Json.parseToJsonElement(tool.spec.parametersJson)
            assertTrue(schema is JsonObject)
            assertEquals("object", (schema as JsonObject)["type"].toString().trim('"'))
        }
    }
}
