package dev.clomie.octavo.core.reference

import dev.clomie.octavo.core.design.DarkOctavoColors
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.MarkdownReference
import dev.clomie.octavo.core.markdown.ReferencedItem
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.CompletableDeferred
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
                        """{"data": {"repository0": {"item1": {"status": null}, "item2": {}}, "repository1": {"item1": {}}}}"""
                    } else {
                        """{"data": {
                          "repository0": {
                            "item1": {"title": "検索を速くする", "issueState": "CLOSED", "stateReason": "NOT_PLANNED"},
                            "item2": {"title": "検索を直す", "pullState": "OPEN", "isDraft": true}
                          },
                          "repository1": {"item1": {"title": "索引を作る", "pullState": "MERGED", "isDraft": false}}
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
                        IN_REVIEW
                    } else {
                        """{"data": {"repository0": {"item1": {"title": "検索を速くする", "issueState": "OPEN"}}}}"""
                    }
                }

            assertEquals(Triple("検索を速くする", "In review", Glyph.IssueFinishing), items.shown().values.single())
        }

    /** 題名を読み終えるのを待ってから細かい状態を問い合わせると、本文の参照が題名に変わるのが遅れる */
    @Test
    fun readsStatusesAlongsideTitles() =
        runTest {
            val asksStatus = CompletableDeferred<Unit>()
            val items =
                read(MarkdownReference(octavo, 1)) { body ->
                    if ("planningStatuses" in body) {
                        asksStatus.complete(Unit)
                        IN_REVIEW
                    } else {
                        asksStatus.await()
                        """{"data": {"repository0": {"item1": {"title": "検索を速くする", "issueState": "OPEN"}}}}"""
                    }
                }

            assertEquals(setOf(MarkdownReference(octavo, 1)), items.keys)
        }

    /** 消えたものと、見る権限の無いものがあっても、ほかのものは読む */
    @Test
    fun skipsUnreadableItems() =
        runTest {
            val items =
                read(MarkdownReference(octavo, 1), MarkdownReference(octavo, 2), MarkdownReference(api, 1)) {
                    """{"data": {
                      "repository0": {"item1": null, "item2": {"title": "検索を直す", "pullState": "OPEN"}},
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

    private companion object {
        const val FINISHING = """{"id": "4", "name": "In review", "category": {"key": "started", "state": "OPEN"}}"""
        const val STARTED = """{"id": "3", "name": "In progress", "category": {"key": "started", "state": "OPEN"}}"""
        val IN_REVIEW =
            """{"data": {"repository0": {"item1": {
              "status": $FINISHING, "repository": {"planningStatuses": ${nodes(STARTED, FINISHING)}}
            }}}}"""
    }
}
