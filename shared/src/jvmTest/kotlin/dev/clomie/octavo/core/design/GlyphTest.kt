package dev.clomie.octavo.core.design

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class GlyphTest {
    /** 使わないアイコンを残さない */
    @Test
    fun usesEveryGlyph() {
        val sources =
            File("src/commonMain")
                .walk()
                .filter { it.extension == "kt" }
                .joinToString("\n") { it.readText() }

        assertEquals(emptyList(), Glyph.entries.filterNot { Regex("""\bGlyph\.${it.name}\b""") in sources })
    }
}
