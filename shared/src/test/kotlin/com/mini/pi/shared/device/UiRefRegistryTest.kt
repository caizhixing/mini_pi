package com.mini.pi.shared.device

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiRefRegistryTest {
    @Test
    fun staleRef() = runTest {
        val refs = UiRefRegistry()
        val serializer = UiTreeSerializer(refs)
        val firstTree = UiTree(app = "com.example.app", nodes = listOf(UiNode(text = "hello")))
        val secondTree = UiTree(app = "com.example.app", nodes = listOf(UiNode(text = "world")))

        val first = firstRef(serializer.serialize(firstTree))
        val repeated = firstRef(serializer.serialize(firstTree))

        assertEquals(first, repeated)
        assertEquals("hello", activeNode(refs, first).text)

        serializer.invalidate()

        assertTrue(refs.resolve(first) is UiRefResolution.Stale)
        assertTrue(refs.resolve("not-a-ref") is UiRefResolution.Unknown)

        val fresh = firstRef(serializer.serialize(secondTree))

        assertNotEquals(first, fresh)
        assertEquals("world", activeNode(refs, fresh).text)
    }

    @Test
    fun olderGenerationIsNotActiveAfterTreeSwitch() = runTest {
        val refs = UiRefRegistry()
        val serializer = UiTreeSerializer(refs)
        val first = firstRef(serializer.serialize(UiTree(nodes = listOf(UiNode(text = "old")))))

        serializer.invalidate()
        val second = firstRef(serializer.serialize(UiTree(nodes = listOf(UiNode(text = "new")))))

        assertEquals(UiRefResolution.Stale, refs.resolve(first))
        assertEquals("new", activeNode(refs, second).text)
    }

    private suspend fun activeNode(refs: UiRefRegistry, ref: String): UiNode {
        val resolution = refs.resolve(ref)
        assertTrue(resolution is UiRefResolution.Active)
        return (resolution as UiRefResolution.Active).node
    }

    private fun firstRef(json: String): String =
        json.substringAfter("\"ref\":\"").substringBefore('"')
}
