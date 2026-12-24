package dev.clomie.octavo.core.github

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TailBufferTest {
    @Test
    fun keepsEverythingThatFits() {
        val tail = TailBuffer(8)

        tail.append("abc".encodeToByteArray(), 3)
        tail.append("de".encodeToByteArray(), 2)

        assertEquals("abcde", tail.toByteArray().decodeToString())
        assertFalse(tail.isCut)
    }

    @Test
    fun keepsOnlyLastBytesAcrossChunks() {
        val tail = TailBuffer(4)

        tail.append("abc".encodeToByteArray(), 3)
        tail.append("defg".encodeToByteArray(), 4)
        tail.append("hi".encodeToByteArray(), 2)

        assertEquals("fghi", tail.toByteArray().decodeToString())
        assertTrue(tail.isCut)
    }

    @Test
    fun keepsOnlyLastBytesOfOneLargeChunk() {
        val tail = TailBuffer(3)

        tail.append("abcdefgh".encodeToByteArray(), 8)

        assertEquals("fgh", tail.toByteArray().decodeToString())
    }

    @Test
    fun ignoresBytesPastCount() {
        val tail = TailBuffer(8)

        tail.append("abcXYZ".encodeToByteArray(), 3)

        assertEquals("abc", tail.toByteArray().decodeToString())
    }
}
