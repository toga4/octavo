package dev.clomie.octavo.core.text

import kotlin.test.Test
import kotlin.test.assertEquals

class ShortCountTest {
    @Test
    fun shortensLargeCounts() {
        mapOf(
            0 to "0",
            999 to "999",
            1_000 to "1k",
            2_580 to "2.6k",
            9_960 to "10k",
            99_960 to "100k",
            257_878 to "258k",
            999_400 to "999k",
            999_500 to "1m",
            1_250_000 to "1.3m",
        ).forEach { (count, text) -> assertEquals(text, count.toShortCount()) }
    }
}
