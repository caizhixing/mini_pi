package com.mini.pi.shared.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiTreeSerializerTest {
    @Test
    fun limits() {
        val json = UiTreeSerializer().serialize(UiTree(app = APP, screen = SCREEN, nodes = listOf(chain(130))))

        assertEquals(MAX_NODES, json.split("\"ref\":").size - 1)
        assertTrue(json.contains("\"truncated\":true"))
        assertTrue(json.startsWith("{\"app\":"))
        assertTrue(json.contains("\"screen\":"))
        assertTrue(json.contains("\"nodes\":["))
        assertTrue(json.endsWith(",\"truncated\":true}"))

        val longText = "a".repeat(81)
        val longJson = UiTreeSerializer().serialize(
            UiTree(nodes = listOf(UiNode(text = longText))),
        )
        assertTrue(longJson.contains("\"text\":\"" + "a".repeat(80) + "\""))
        assertFalse(longJson.contains(longText))
    }

    @Test
    fun masksPassword() {
        val secret = "hunter2-secret-密码"
        val json = UiTreeSerializer().serialize(
            UiTree(nodes = listOf(UiNode(text = secret, desc = secret, password = true))),
        )

        assertTrue(json.contains("\"text\":\"••••\""))
        assertTrue(json.contains("\"password\":true"))
        assertFalse(json.contains(secret))
        assertFalse(json.contains("hunter2"))
    }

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
