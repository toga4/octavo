package dev.clomie.octavo.feature.review

import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.feature.review.FakeReviews.Companion.note
import dev.clomie.octavo.feature.review.FakeReviews.Companion.ref
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ReviewApiTest {
    private val gitHub = FakeReviews()

    @Test
    fun sendsNotesOnLines() =
        runTest {
            send(
                note(1, listOf("    first()", "    second()"), start = 11),
                note(2, listOf("    old()"), start = 11, side = DiffSide.Before),
            )

            val review = gitHub.sent.single()
            assertEquals(
                listOf("pull-1", "head", "APPROVE", "全体の文"),
                listOf("pullRequestId", "commitOID", "event", "body").map { review.getValue(it).jsonPrimitive.content },
            )
            assertEquals(
                Json.parseToJsonElement(
                    """[
                        {"path": "src/Line.kt", "body": "コメント 1", "side": "RIGHT", "line": 12, "startSide": "RIGHT", "startLine": 11},
                        {"path": "src/Line.kt", "body": "コメント 2", "side": "LEFT", "line": 11}
                    ]""",
                ),
                review["threads"],
            )
        }

    /** push で行がずれても、書いた時点のコードと同じ行に付ける */
    @Test
    fun followsMovedLines() =
        runTest {
            send(note(1, listOf("    second()"), start = 3))

            assertEquals(listOf("12"), gitHub.sentThreads().map { it.getValue("line").jsonPrimitive.content })
        }

    /** GitHub は、差分に無い行へのコメントが 1 つでもあると、レビュー全体を断る */
    @Test
    fun putsNotesOutsideDiffIntoBody() =
        runTest {
            send(
                note(1, listOf("hidden()"), start = 100),
                note(2, listOf("gone()"), start = 1, path = "src/Gone.kt"),
                note(3, listOf("    first()"), start = 11),
            )

            assertEquals(
                """
                全体の文

                `src/Line.kt` 100
                ```kt
                hidden()
                ```
                コメント 1

                `src/Gone.kt` 1
                ```kt
                gone()
                ```
                コメント 2
                """.trimIndent(),
                gitHub.sent
                    .single()
                    .getValue("body")
                    .jsonPrimitive.content,
            )
            assertEquals(1, gitHub.sentThreads().size)
        }

    @Test
    fun findsFilesOnLaterPages() =
        runTest {
            gitHub.files = (1..150).associate { "src/File$it.kt" to FakeReviews.PATCH }

            send(note(1, listOf("    first()"), start = 11, path = "src/File150.kt"))

            assertEquals(1, gitHub.sentThreads().size)
        }

    /** 見ていないコードを、見たことにしない */
    @Test
    fun refusesWhenPullIsUpdated() =
        runTest {
            gitHub.head = "next"

            val _ = assertFailsWith<GitHubException.Refused> { send() }

            assertEquals(emptyList(), gitHub.sent)
        }

    @Test
    fun refusesWhenPendingReviewRemains() =
        runTest {
            gitHub.pendingReviews = 1

            val _ = assertFailsWith<GitHubException.Refused> { send() }

            assertEquals(emptyList(), gitHub.sent)
        }

    private suspend fun send(vararg notes: Note) =
        ReviewApi(gitHub.client()).send(ref, Review("head", Verdict.Approve, "全体の文", notes.toList()))

    private fun FakeReviews.sentThreads() = (sent.single().getValue("threads") as JsonArray).map { it.jsonObject }
}
