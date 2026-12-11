package com.mini.pi.core

import com.mini.pi.core.tool.JsonSchemaValidator
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreSmokeTest {
    @Test
    fun tokenEstimatorCountsCharacters() {
        assertTrue(TokenEstimator.estimateText("hello world") > 0)
        assertEquals(0, TokenEstimator.estimateText(""))
    }

    @Test
    fun sessionProjectionKeepsMessagesInOrder() {
        val entries = listOf(
            MessageEntry("1", null, 1, ChatMessage.user("hi")),
            MessageEntry("2", "1", 2, ChatMessage.assistant("hello")),
        )
        val messages = SessionProjection.project(entries)
        assertEquals(2, messages.size)
        assertEquals(MessageRole.USER, messages[0].role)
        assertEquals(MessageRole.ASSISTANT, messages[1].role)
    }

    @Test
    fun schemaValidatorRejectsMissingRequiredField() {
        val args = Json.parseToJsonElement("{}") as JsonObject
        val errors = JsonSchemaValidator.validate(
            """{"type":"object","properties":{"path":{"type":"string"}},"required":["path"]}""",
            args,
        )
        assertEquals(1, errors.size)
    }
}
