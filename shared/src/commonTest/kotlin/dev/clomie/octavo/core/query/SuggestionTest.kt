package dev.clomie.octavo.core.query

import dev.clomie.octavo.core.github.RepositoryRef
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SuggestionTest {
    private val octavo = RepositoryRef("toga4", "octavo")
    private val today = LocalDate(2026, 3, 5)

    /** 見ている種類で使える条件だけを並べる。名前の途中の語が合うものは、後ろに並べる */
    @Test
    fun offersUsableNames() {
        assertEquals(
            listOf("review:", "review-requested:", "reviewed-by:", "review-involves:", "reactions:", "repo:"),
            QueryScope(QueryTarget.Pulls).offer(null, "re"),
        )
        assertEquals(listOf("head:"), QueryScope(QueryTarget.Pulls).offer(null, "hea"))
        assertEquals(listOf("author-date:", "committer-date:"), QueryScope(QueryTarget.Commits).offer(null, "date"))
        assertFalse("label:" in QueryScope(QueryTarget.Code).offer(null, ""))
    }

    /** 1 つのリポジトリの中を探すときは、ほかの場所の条件を捨てるため、並べない */
    @Test
    fun hidesPlacesInRepository() {
        assertTrue("repo:" in QueryScope(QueryTarget.Code).offer(null, ""))
        assertFalse("repo:" in QueryScope(QueryTarget.Code, octavo).offer(null, ""))
        assertEquals(listOf(Qualifier.Repo), QueryScope(QueryTarget.Code, octavo).rejected("a repo:x/y path:src"))
    }

    @Test
    fun offersValuesOfTarget() {
        assertEquals(listOf("sponsorable"), QueryScope(QueryTarget.People).offer(Qualifier.Is, ""))
        assertEquals(listOf("merged", "unmerged"), QueryScope(QueryTarget.Pulls).offer(Qualifier.Is, "mer"))
        assertEquals(emptyList(), QueryScope(QueryTarget.Commits).offer(Qualifier.Label, ""))
        assertEquals(
            listOf(">=2026-02-26", ">=2026-02-05", ">=2026-01-01", "2025-01-01..2025-12-31"),
            QueryScope(QueryTarget.Pulls).offer(Qualifier.Created, ""),
        )
    }

    /** PR と Issue の値のうち、Discussion では絞れないものを出さない */
    @Test
    fun offersValuesOfDiscussions() {
        val scope = QueryScope(QueryTarget.Discussions, octavo)
        val found = mapOf(RemoteValues.Categories to listOf("Q&A", "Ideas"))

        assertEquals(listOf("answered-by:"), scope.offer(null, "ans"))
        assertEquals(emptyList(), scope.offer(null, "reac"))
        assertEquals(listOf("label"), scope.offer(Qualifier.No, ""))
        assertEquals(listOf("resolved", "outdated", "duplicate"), scope.offer(Qualifier.Reason, ""))
        assertEquals(listOf("Q&A"), scope.offer(Qualifier.Category, "q", found))
        assertEquals(emptyList(), scope.offer(Qualifier.Sort, "").filter { it.startsWith("created") })
    }

    /** 決まった値の後に、GitHub から読んだ値を並べる。リポジトリの中では、そこにあるラベルだけを並べる */
    @Test
    fun joinsFoundValues() {
        val found = mapOf(RemoteValues.People to listOf("hana-k", "ren-m"), RemoteValues.Labels to listOf("不具合"))
        val scope = QueryScope(QueryTarget.Issues, octavo)

        assertEquals(listOf("@me", "hana-k", "ren-m"), scope.offer(Qualifier.Author, "", found))
        assertEquals(listOf("ren-m"), scope.offer(Qualifier.Author, "ren", found))
        assertEquals(listOf("不具合"), scope.offer(Qualifier.Label, "", found))
        assertTrue("bug" in QueryScope(QueryTarget.Issues).offer(Qualifier.Label, "", found))
    }

    /** 書いた値がそのまま GitHub に届くため、空の候補や、同じ候補を並べない */
    @Test
    fun hasValidValues() {
        for (target in QueryTarget.entries) {
            for (qualifier in Qualifier.entries.filter { target in it.targets }) {
                val values = qualifier.fixedValues(QueryScope(target), today).map { it.text }
                assertEquals(values.filter { it.isNotBlank() }.distinct(), values, "$target の ${qualifier.key}")
            }
        }
    }

    private fun QueryScope.offer(
        qualifier: Qualifier?,
        word: String,
        found: Map<RemoteValues, List<String>> = emptyMap(),
    ): List<String> {
        val draft = QueryDraft(0, 0, qualifier, word)
        return suggestionsFor(
            draft,
            this,
            found.mapValues { (_, texts) ->
                texts.map(::Suggestion)
            },
            today,
        ).map { it.text }
    }
}
