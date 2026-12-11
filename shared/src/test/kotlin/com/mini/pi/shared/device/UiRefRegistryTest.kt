package com.mini.pi.shared.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiRefRegistryTest {
    @Test
    fun staleRef() {
        val refs = UiRefRegistry()
        val serializer = UiTreeSerializer(refs)
        val tree = UiTree(app = "com.example.app", nodes = listOf(UiNode(text = "hello")))

        val first = firstRef(serializer.serialize(tree))
        val second = firstRef(serializer.serialize(tree))

        assertEquals(first, second)
        assertTrue(refs.resolve(first) is UiRefResolution.Active)

        serializer.invalidate()

        assertTrue(refs.resolve(first) is UiRefResolution.Stale)

        val fresh = firstRef(serializer.serialize(tree))

        assertNotEquals(first, fresh)
        assertTrue(refs.resolve(fresh) is UiRefResolution.Active)
    }

    private fun firstRef(json: String): String =
        json.substringAfter("\"ref\":\"").substringBefore('"')
}
