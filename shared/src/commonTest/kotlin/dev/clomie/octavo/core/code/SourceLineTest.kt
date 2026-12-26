package dev.clomie.octavo.core.code

import dev.clomie.octavo.core.design.DarkSyntaxColors
import kotlin.test.Test
import kotlin.test.assertEquals

class SourceLineTest {
    /** 数の後ろの文字と、キーワード・コメント・文字列は、名前ではない */
    @Test
    fun readsNames() {
        assertEquals(
            listOf("Composable", "row_1", "load", "size"),
            namesOf("""@Composable val row_1 = load(0xFF, 1.5f, "text $1") // size""") + namesOf("size"),
        )
        assertEquals(listOf("a", "name", "size"), namesOf("""val a = "名前 ${'$'}name と ${'$'}{size} と text""""))
    }

    @Test
    fun findsWholeNames() {
        val line = read("size = sizes.size + resize")

        assertEquals(listOf(0..3, 13..16), line.occurrences("size"))
        assertEquals(emptyList(), line.occurrences("Size"))
    }

    /** 折り返しと、広げたタブがあっても、押した所の名前が分かる */
    @Test
    fun marksNamesInShownText() {
        for (columns in listOf(null, 12, 20)) {
            val shown =
                read("\tval first = secondLongName(third)")
                    .toAnnotatedString(columns, DarkSyntaxColors, marksNames = true)
            val found = shown.text.indices.groupBy({ shown.nameAt(it) }) { shown.text[it] }

            assertEquals(setOf(null, "first", "secondLongName", "third"), found.keys, "$columns")
            for ((name, characters) in found) {
                if (name != null) assertEquals(name, characters.joinToString(""), "$columns")
            }
        }
    }

    private fun namesOf(source: String) = read(source).let { line -> line.names().map { line.text.substring(it) } }

    private fun read(source: String) = SourceLine.readAll("a.kt", listOf(source)).single()
}
