package dev.clomie.octavo.core.reference

import dev.clomie.octavo.core.design.DarkOctavoColors
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.MarkdownReference
import dev.clomie.octavo.core.markdown.ReferencedItem
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.feature.issues.issueStatusesResponse
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

class ReferenceApiTest {
    private val octavo = RepositoryRef("toga4", "octavo")
    private val api = RepositoryRef("nagi", "api")

    @Test
    fun readsTitlesAndStates() =
        runTest {
            val items =
                read(MarkdownReference(octavo, 1), MarkdownReference(octavo, 2), MarkdownReference(api, 1)) { body ->
                    if ("planningStatuses" in body) {
                        """{"data": {"nodes": []}}"""
                    } else {
                        """{"data": {
                          "repository0": {
                            "item1": {"id": "I_1", "title": "検索を速くする", "issueState": "CLOSED", "stateReason": "NOT_PLANNED"},
                            "item2": {"id": "PR_2", "title": "検索を直す", "pullState": "OPEN", "isDraft": true}
                          },
                          "repository1": {"item1": {"id": "PR_1", "title": "索引を作る", "pullState": "MERGED", "isDraft": false}}
                        }}"""
                    }
                }

            assertEquals(
                mapOf(
                    MarkdownReference(octavo, 1) to Triple("検索を速くする", "Not planned", Glyph.SlashedCircle),
                    MarkdownReference(octavo, 2) to Triple("検索を直す", "Draft", Glyph.Draft),
                    MarkdownReference(api, 1) to Triple("索引を作る", "Merged", Glyph.Merge),
                ),
                items.shown(),
            )
        }

    /** GitHub の Web と同じく、Issue の細かい状態で見せる */
    @Test
    fun readsDetailedStatus() =
        runTest {
            val items =
                read(MarkdownReference(octavo, 1)) { body ->
                    if ("planningStatuses" in body) {
                        issueStatusesResponse(id = "I_1")
                    } else {
                        """{"data": {"repository0": {"item1": {"id": "I_1", "title": "検索を速くする", "issueState": "OPEN"}}}}"""
                    }
                }

            assertEquals(Triple("検索を速くする", "In review", Glyph.IssueFinishing), items.shown().values.single())
        }

    /** 消えたものと、見る権限の無いものがあっても、ほかのものは読む */
    @Test
    fun skipsUnreadableItems() =
        runTest {
            val items =
                read(MarkdownReference(octavo, 1), MarkdownReference(octavo, 2), MarkdownReference(api, 1)) {
                    """{"data": {
                      "repository0": {"item1": null, "item2": {"id": "PR_2", "title": "検索を直す", "pullState": "OPEN"}},
                      "repository1": null
                    }, "errors": [{"message": "Could not resolve", "type": "NOT_FOUND", "path": ["repository1"]}]}"""
                }

            assertEquals(setOf(MarkdownReference(octavo, 2)), items.keys)
        }

    @Test
    fun ignoresFailure() =
        runTest {
            assertEquals(emptyMap(), read(MarkdownReference(octavo, 1)) { throw IOException("unreachable") })
        }

    private suspend fun read(
        vararg references: MarkdownReference,
        answer: suspend (body: String) -> String,
    ): Map<MarkdownReference, ReferencedItem> = ReferenceApi(fakeGitHub(answer)).read(references.toSet())

    private fun Map<MarkdownReference, ReferencedItem>.shown() =
        mapValues { (_, item) -> item.look(DarkOctavoColors).let { Triple(item.title, it.label, it.glyph) } }
}
