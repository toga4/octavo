package dev.clomie.octavo.feature.file

import dev.clomie.octavo.core.github.LineRange
import kotlin.test.Test
import kotlin.test.assertEquals

class BlameTest {
    @Test
    fun findsRangeOfLine() {
        val blame = Blame(listOf(range(1, 1), range(2, 5), range(6, 6)))

        assertEquals(listOf(null, 1, 2, 2, 2, 2, 6, null), (0..7).map { blame.at(it)?.lines?.first })
        assertEquals(listOf(1, 2, 6), (0..7).mapNotNull { blame.startingAt(it)?.lines?.first })
    }

    private fun range(
        first: Int,
        last: Int,
    ) = BlameRange(LineRange(first, last), "C_$first", "c0ffee", age = 1)
}
