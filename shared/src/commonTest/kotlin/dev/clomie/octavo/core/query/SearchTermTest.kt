package dev.clomie.octavo.core.query

import kotlin.test.Test
import kotlin.test.assertEquals

class SearchTermTest {
    @Test
    fun splitsConditionsAndWords() {
        val words = """a -label:"good first issue" (IS:open OR author:hana-k) std::vector"""

        assertEquals(
            listOf(
                null to "a",
                Qualifier.Label to "\"good first issue\"",
                Qualifier.Is to "open",
                null to "OR",
                Qualifier.Author to "hana-k",
                null to "std::vector",
            ),
            words.toSearchTerms().map { it.qualifier to it.value },
        )
        assertEquals("-label:\"good first issue\"", words.substring(words.toSearchTerms()[1].range))
    }

    /** 引用符の中の空白と条件は、探す文字である */
    @Test
    fun keepsQuotedWords() {
        assertEquals(
            listOf("\"a \\\"b\\\" repo:x/y\"", "c"),
            "\"a \\\"b\\\" repo:x/y\" c".toSearchTerms().map { it.value },
        )
    }

    @Test
    fun findsUnfinishedConditions() {
        val unfinished = listOf("author:", "label:\"", "label:\"good fi", "label:\"a\\\"", "label:\"a\\")
        val finished = listOf("author:a", "label:\"good first\"", "\"a", "http:", "a")

        assertEquals(unfinished, (unfinished + finished).filter { it.toSearchTerms().single().isUnfinished })
    }
}
