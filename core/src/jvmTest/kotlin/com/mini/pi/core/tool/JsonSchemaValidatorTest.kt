package com.mini.pi.core.tool

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonSchemaValidatorTest {
    private fun objectSchema(properties: String, required: List<String>): String {
        val requiredPart = if (required.isEmpty()) {
            ""
        } else {
            ", \"required\": " + required.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
        }
        return """{"type":"object","properties":$properties$requiredPart}"""
    }

    private fun arguments(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

    @Test
    fun `合法参数通过校验`() {
        val schema = objectSchema("""{"path":{"type":"string"}}""", listOf("path"))

        assertTrue(
            JsonSchemaValidator.validate(schema, arguments("""{"path":"src/Main.kt"}""")).isEmpty(),
        )
    }

    @Test
    fun `缺少 required 字段返回错误`() {
        val schema = objectSchema("""{"path":{"type":"string"}}""", listOf("path"))

        val errors = JsonSchemaValidator.validate(schema, arguments("{}"))

        assertEquals(1, errors.size)
        assertTrue(errors.single().contains("path"))
        assertTrue(errors.single().contains("缺少必填字段"))
    }

    @Test
    fun `整数类型不匹配`() {
        val schema = objectSchema("""{"limit":{"type":"integer"}}""", emptyList())

        val errors = JsonSchemaValidator.validate(schema, arguments("""{"limit":"many"}"""))

        assertEquals(1, errors.size)
        assertTrue(errors.single().contains("limit"))
        assertTrue(errors.single().contains("必须是整数"))
    }

    @Test
    fun `minimum 与 maximum 越界`() {
        val schema = objectSchema("""{"limit":{"type":"integer","minimum":1,"maximum":100}}""", emptyList())

        val tooSmall = JsonSchemaValidator.validate(schema, arguments("""{"limit":0}"""))
        assertTrue(tooSmall.single().contains("不能小于"))
        assertTrue(tooSmall.single().contains("1.0"))

        val tooLarge = JsonSchemaValidator.validate(schema, arguments("""{"limit":101}"""))
        assertTrue(tooLarge.single().contains("不能大于"))
        assertTrue(tooLarge.single().contains("100.0"))
    }

    @Test
    fun `枚举值不匹配`() {
        val schema = objectSchema("""{"mode":{"type":"string","enum":["fast","safe"]}}""", emptyList())

        val errors = JsonSchemaValidator.validate(schema, arguments("""{"mode":"slow"}"""))

        assertEquals(1, errors.size)
        assertTrue(errors.single().contains("必须是以下之一"))
        assertTrue(errors.single().contains("fast"))
    }

    @Test
    fun `嵌套对象字段错误带子路径`() {
        val schema = """{"type":"object","properties":{"config":{"type":"object","properties":{"name":{"type":"string"}},"required":["name"]}}}"""

        val errors = JsonSchemaValidator.validate(schema, arguments("""{"config":{}}"""))

        assertEquals(1, errors.size)
        assertTrue(errors.single().contains("config.name"))
    }

    @Test
    fun `数组元素错误带下标路径`() {
        val schema = objectSchema("""{"tags":{"type":"array","items":{"type":"string"}}}""", emptyList())

        val errors = JsonSchemaValidator.validate(schema, arguments("""{"tags":["ok",1]}"""))

        assertEquals(1, errors.size)
        assertTrue(errors.single().contains("tags[1]"))
    }

    @Test
    fun `非法 schema 本身返回错误`() {
        val errors = JsonSchemaValidator.validate("not json", arguments("{}"))

        assertEquals(1, errors.size)
        assertTrue(errors.single().contains("schema"))
    }

    @Test
    fun `顶层不是对象的 schema 返回错误`() {
        val errors = JsonSchemaValidator.validate("[]", arguments("{}"))

        assertEquals(1, errors.size)
        assertTrue(errors.single().contains("schema"))
    }
}
