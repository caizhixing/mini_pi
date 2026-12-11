package com.mini.pi.shared.device

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiTreeSerializerTest {
    @Test
    fun limits() = runTest {
        assertNodeBudget(119, truncated = false)
        assertNodeBudget(120, truncated = false)
        assertNodeBudget(121, truncated = true)

        val exactlyEighty = "a".repeat(80)
        val overEighty = "a".repeat(81)
        assertTrue(serializeText(exactlyEighty).contains("\"text\":\"$exactlyEighty\""))
        assertFalse(serializeText(overEighty).contains(overEighty))
        assertTrue(serializeText(overEighty).contains("\"text\":\"" + "a".repeat(80) + "\""))

        val emoji = "😀"
        val eightyEmoji = emoji.repeat(80)
        val eightyOneEmoji = emoji.repeat(81)
        assertEquals(eightyEmoji, textOf(serializeText(eightyEmoji)))
        val truncatedEmoji = textOf(serializeText(eightyOneEmoji))
        assertEquals(eightyEmoji, truncatedEmoji)
        assertEquals(80, Character.codePointCount(truncatedEmoji, 0, truncatedEmoji.length))
        assertFalse(Character.isHighSurrogate(truncatedEmoji.last()))
    }

    @Test
    fun masksPassword() = runTest {
        val secret = "hunter2-secret-密码"
        val visible = "visible-label"
        val json = UiTreeSerializer().serialize(
            UiTree(
                nodes = listOf(
                    UiNode(text = secret, desc = secret, password = true),
                    UiNode(text = visible),
                    UiNode(password = true),
                ),
            ),
        )

        assertTrue(json.contains("\"text\":\"••••\""))
        assertTrue(json.contains("\"text\":\"$visible\""))
        assertTrue(json.contains("\"password\":true"))
        assertFalse(json.contains(secret))
        assertFalse(json.contains("hunter2"))
    }

    @Test
    fun replaceInvalidatesPreviousGeneration() = runTest {
        val refs = UiRefRegistry()
        val serializer = UiTreeSerializer(refs)
        val first = serializer.serialize(UiTree(nodes = listOf(UiNode(text = "first"))))
        val firstRef = first.substringAfter("\"ref\":\"").substringBefore('"')
        assertTrue(refs.resolve(firstRef) is UiRefResolution.Active)

        val second = serializer.replace(UiTree(nodes = listOf(UiNode(text = "second"))))
        val secondRef = second.substringAfter("\"ref\":\"").substringBefore('"')

        assertTrue(refs.resolve(firstRef) is UiRefResolution.Stale)
        assertTrue(refs.resolve(secondRef) is UiRefResolution.Active)
        assertFalse(firstRef == secondRef)
    }

    @Test
    fun escapesControlCharacters() = runTest {
        val json = UiTreeSerializer().serialize(UiTree(nodes = listOf(UiNode(text = "a\u000Bb"))))

        assertTrue(json.contains("\"text\":\"a\\u000bb\""))
        assertFalse(json.contains("\\u11"))
    }

    private suspend fun assertNodeBudget(count: Int, truncated: Boolean) {
        val json = UiTreeSerializer().serialize(UiTree(app = APP, screen = SCREEN, nodes = listOf(chain(count))))

        assertEquals(minOf(count, MAX_NODES), json.split("\"ref\":").size - 1)
        assertEquals(truncated, json.contains("\"truncated\":true"))
        assertTrue(json.startsWith("{\"app\":"))
        assertTrue(json.contains("\"screen\":"))
        assertTrue(json.contains("\"nodes\":["))
        assertTrue(json.endsWith(",\"truncated\":$truncated}"))
    }

    private suspend fun serializeText(text: String): String =
        UiTreeSerializer().serialize(UiTree(nodes = listOf(UiNode(text = text))))

    private fun textOf(json: String): String =
        json.substringAfter("\"text\":\"").substringBefore('"')

    private fun chain(count: Int): UiNode {
        var node = UiNode(text = "leaf")
        repeat(count - 1) {
            node = UiNode(children = listOf(node))
        }
        return node
    }

    private companion object {
        const val APP = "com.example.app"
        const val SCREEN = "MainActivity"
        const val MAX_NODES = 120
    }
}
