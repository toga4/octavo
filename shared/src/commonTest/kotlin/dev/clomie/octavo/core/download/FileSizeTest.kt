package dev.clomie.octavo.core.download

import kotlin.test.Test
import kotlin.test.assertEquals

class FileSizeTest {
    @Test
    fun writesInReadableUnit() {
        val sizes = listOf(0L, 999, 1_000, 1_749, 999_949, 999_950, 11_733_339, 22_400_000_000, 5_000_000_000_000)

        assertEquals(
            listOf("0 B", "999 B", "1.0 kB", "1.7 kB", "999.9 kB", "1.0 MB", "11.7 MB", "22.4 GB", "5000.0 GB"),
            sizes.map(::fileSizeText),
        )
    }
}
