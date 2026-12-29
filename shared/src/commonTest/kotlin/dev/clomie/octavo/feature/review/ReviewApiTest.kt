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
    fun readsPendingReview() =
        runTest {
            gitHub.pending = pending

            assertEquals(pending, ReviewApi(gitHub.client()).target(ref).pending)
        }

    /** 行が無くなったコメントには、書いた時点の行を見せる */
    @Test
    fun showsPlacesOfPendingComments() {
        val places =
            listOf(
                PendingCommentNode("1", "src/Line.kt", "", startLine = 11, line = 12, originalLine = 3),
                PendingCommentNode("2", "src/Line.kt", "", originalStartLine = 3, originalLine = 4),
                PendingCommentNode("3", "src/Line.kt", "", originalLine = 4),
                PendingCommentNode("4", "src/Line.kt", ""),
            ).map { it.toPending().place }

        assertEquals(listOf("Line.kt:11–12", "Line.kt:3–4", "Line.kt:4", "Line.kt"), places)
    }

    /** 書きかけのレビューが残っていると、GitHub は新しいレビューを受け付けない */
    @Test
    fun addsNotesToPendingReview() =
        runTest {
            gitHub.pending = pending
            val added = mutableListOf<Int>()

            send(note(1, listOf("    first()"), start = 11), note(2, listOf("hidden()"), start = 100)) {
                added += it.id
            }

            assertEquals(emptyList(), gitHub.sent)
            assertEquals(listOf(1), added)
            val submitted = gitHub.submitted.single().mapValues { it.value.jsonPrimitive.content }
            assertEquals(listOf("review-1", "APPROVE"), listOf("pullRequestReviewId", "event").map(submitted::getValue))
            assertEquals(
                """
                書きかけの文

                全体の文

                `src/Line.kt` 100
                ```kt
                hidden()
                ```
                コメント 2
                """.trimIndent(),
                submitted["body"],
            )
        }

    /** GitHub は、行に付けられなかったコメントを、失敗と伝えずに捨てる */
    @Test
    fun putsRefusedNotesIntoBody() =
        runTest {
            gitHub.pending = pending.copy(text = "")
            gitHub.refusedLines = setOf(11)
            val added = mutableListOf<Int>()

            send(note(1, listOf("    first()"), start = 11)) { added += it.id }

            assertEquals(emptyList(), added)
            val body =
                gitHub.submitted
                    .single()
                    .getValue("body")
                    .jsonPrimitive.content
            assertEquals("全体の文\n\n`src/Line.kt` 11\n```kt\n    first()\n```\nコメント 1", body)
        }

    private val pending =
        PendingReview(
            "review-1",
            "書きかけの文",
            listOf(
                PendingComment("comment-1", "Line.kt:12", "1 つ目"),
                PendingComment("comment-2", "Line.kt:13", "2 つ目"),
                PendingComment("comment-3", "Line.kt", "ファイル全体"),
            ),
        )

    private suspend fun send(
        vararg notes: Note,
        onAdd: suspend (Note) -> Unit = {},
    ) {
        val api = ReviewApi(gitHub.client())
        api.send(api.target(ref), Review("head", Verdict.Approve, "全体の文", notes.toList()), onAdd)
    }

    private fun FakeReviews.sentThreads() = (sent.single().getValue("threads") as JsonArray).map { it.jsonObject }
}
