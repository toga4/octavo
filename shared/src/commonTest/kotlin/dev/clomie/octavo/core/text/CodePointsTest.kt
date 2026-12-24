package dev.clomie.octavo.core.text

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CodePointsTest {
    @Test
    fun takesWholeCharacters() {
        assertEquals("a", "a😀b".takeWhole(2))
        assertEquals("a😀", "a😀b".takeWhole(3))
        assertEquals("𠮷", "𠮷𠮷".takeWhole(3))
        assertEquals("abc", "abc".takeWhole(10))
        assertEquals("", "".takeWhole(0))
    }

    @Test
    fun takesFirstCharacter() {
        assertEquals("😀", "😀x".firstCharacter())
        assertEquals("a", "abc".firstCharacter())
        assertEquals("", "".firstCharacter())
    }

    @Test
    fun readsCodePointsAroundIndex() {
        val text = "a𠮷b"

        assertEquals(0x20BB7, text.codePointAtIndex(1))
        assertEquals('b'.code, text.codePointAtIndex(3))
        assertEquals(0x20BB7, text.codePointBefore(3))
        assertEquals('a'.code, text.codePointBefore(1))
        assertTrue(text.splitsPair(2))
        assertFalse(text.splitsPair(1))
        assertFalse(text.splitsPair(3))
    }
}
