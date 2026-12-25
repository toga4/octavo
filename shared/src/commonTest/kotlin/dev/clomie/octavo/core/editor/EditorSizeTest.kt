package dev.clomie.octavo.core.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EditorSizeTest {
    private val size = EditorSize(minHeight = 100f, snapDistance = 50f)

    @Test
    fun growsWithTextUpToShareOfSpace() {
        assertEquals(0..400, size.heightsIn(1000))
        // 横向きでキーボードを出したときのように狭くても、2 行は書ける
        assertEquals(0..100, size.heightsIn(150))
        assertEquals(0..60, size.heightsIn(60))
        assertFalse(size.isFixed)
    }

    @Test
    fun followsFinger() {
        size.measured(height = 200, space = 1000)

        size.drag(150f)
        size.drag(-50f)
        size.release()

        assertEquals(300..300, size.heightsIn(1000))
        assertTrue(size.isFixed)
        assertFalse(size.isExpanded)
        // キーボードが出て狭くなれば、その高さに収める
        assertEquals(250..250, size.heightsIn(250))
    }

    @Test
    fun staysWithinSpaceWhileDragging() {
        size.measured(height = 200, space = 1000)

        size.drag(5000f)
        assertEquals(1000..1000, size.heightsIn(1000))
        size.drag(-5000f)
        assertEquals(100..100, size.heightsIn(1000))
    }

    @Test
    fun expandsWhenReleasedNearTop() {
        size.measured(height = 200, space = 1000)

        size.drag(749f)
        size.release()
        assertFalse(size.isExpanded)

        size.drag(1f)
        // 指を離すまでは、後ろの画面を隠さない
        assertFalse(size.isExpanded)
        size.release()
        assertTrue(size.isExpanded)
        assertEquals(1100..1100, size.heightsIn(1100))
    }

    @Test
    fun shrinksWhenExpandedEditorIsPulledDown() {
        size.toggle()
        size.measured(height = 1100, space = 1100)

        size.drag(30f)
        assertTrue(size.isExpanded)
        size.drag(-300f)
        size.release()

        assertFalse(size.isExpanded)
        assertEquals(800..800, size.heightsIn(1000))
    }

    @Test
    fun returnsToTextHeightWithButton() {
        size.measured(height = 200, space = 1000)
        size.drag(300f)

        size.toggle()
        assertEquals(1000..1000, size.heightsIn(1000))
        size.toggle()

        assertEquals(0..400, size.heightsIn(1000))
        assertFalse(size.isFixed)
    }
}
