package dev.clomie.octavo.feature.pull

import kotlin.test.Test
import kotlin.test.assertEquals

class ChangeSquaresTest {
    @Test
    fun splitsByRatio() {
        assertEquals(4 to 1, changeSquares(866, 88))
        assertEquals(4 to 1, changeSquares(10_000, 1))
        assertEquals(1 to 4, changeSquares(1, 10_000))
        assertEquals(5 to 0, changeSquares(10_000, 0))
        assertEquals(0 to 5, changeSquares(0, 6))
    }

    @Test
    fun showsFewLinesAsTheyAre() {
        assertEquals(0 to 0, changeSquares(0, 0))
        assertEquals(1 to 0, changeSquares(1, 0))
        assertEquals(3 to 2, changeSquares(3, 2))
    }
}
