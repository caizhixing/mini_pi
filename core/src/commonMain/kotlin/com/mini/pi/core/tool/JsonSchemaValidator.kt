package com.mini.pi.core.tool

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * JSON Schema 子集校验器：type / required / properties / enum / items / minimum / maximum。
 * 只覆盖本项目 5 个工具用到的关键字；未知关键字忽略。
 */
internal object SchemaValidator {
    fun validate(schemaJson: String, args: JsonObject): List<String> {
        val schema = runCatching {
            Json.parseToJsonElement(schemaJson) as? JsonObject
        }.getOrNull() ?: return listOf("工具 schema 不是合法 JSON 对象")

        val errors = mutableListOf<String>()
        validateObject(schema, args, "", errors)
        return errors
    }

    private fun validateObject(schema: JsonObject, value: JsonObject, path: String, errors: MutableList<String>) {
        val required = schema["required"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: JsonArray(emptyList())
        for (element in required) {
            val name = element.jsonPrimitive.content
            if (!value.containsKey(name)) {
                errors += "${field(path, name)} 缺少必填字段"
            }
        }

        val properties = schema["properties"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: return
        for ((name, propertySchema) in properties) {
            if (!value.containsKey(name)) continue
            val property = value[name] ?: continue
            if (property is JsonNull && propertySchema.jsonObject["nullable"]?.jsonPrimitive?.booleanOrNull == true) continue
            validateValue(propertySchema.jsonObject, property, field(path, name), errors)
        }
    }

    private fun validateValue(schema: JsonObject, value: JsonElement, path: String, errors: MutableList<String>) {
        val type = schema["type"]?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
        when (type) {
            "string" -> if (value !is JsonPrimitive || !value.isString) errors += "$path 必须是字符串"
            "integer" -> {
                val number = (value as? JsonPrimitive)?.intOrNull
                if (number == null) errors += "$path 必须是整数" else validateRange(schema, number.toDouble(), path, errors)
            }
            "number" -> {
                val number = (value as? JsonPrimitive)?.doubleOrNull
                if (number == null) errors += "$path 必须是数字" else validateRange(schema, number, path, errors)
            }
            "boolean" -> if ((value as? JsonPrimitive)?.booleanOrNull == null) errors += "$path 必须是布尔值"
            "object" -> {
                val obj = value as? JsonObject
                if (obj == null) errors += "$path 必须是对象" else validateObject(schema, obj, path, errors)
            }
            "array" -> {
                val array = value as? JsonArray
                if (array == null) {
                    errors += "$path 必须是数组"
                } else {
                    val itemSchema = schema["items"]?.jsonObject
                    if (itemSchema != null) {
                        array.forEachIndexed { index, item -> validateValue(itemSchema, item, "$path[$index]", errors) }
                    }
                }
            }
        }

        val enumValues = schema["enum"]?.let { runCatching { it.jsonArray }.getOrNull() }
        if (enumValues != null && enumValues.none { it == value }) {
            errors += "$path 必须是以下之一：${enumValues.joinToString { it.toString() }}"
        }
    }

    private fun validateRange(schema: JsonObject, number: Double, path: String, errors: MutableList<String>) {
        val minimum = schema["minimum"]?.jsonPrimitive?.doubleOrNull
        if (minimum != null && number < minimum) errors += "$path 不能小于 $minimum"
        val maximum = schema["maximum"]?.jsonPrimitive?.doubleOrNull
        if (maximum != null && number > maximum) errors += "$path 不能大于 $maximum"
    }

    private fun field(base: String, name: String): String = if (base.isEmpty()) name else "$base.$name"
}
