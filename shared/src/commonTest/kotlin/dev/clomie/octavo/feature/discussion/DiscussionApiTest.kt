package dev.clomie.octavo.feature.discussion

import dev.clomie.octavo.core.discussion.CloseReason
import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DiscussionApiTest {
    private val sent = mutableListOf<String>()
    private var answer: (String) -> String = { discussionResponse() }

    @Test
    fun readsDiscussion() =
        runTest {
            val option = { id: String, count: Int, isMine: Boolean ->
                """{"id": "$id", "option": "$id", "totalVoteCount": $count, "viewerHasVoted": $isMine}"""
            }
            answer = {
                discussionResponse(
                    """,
                    "answer": ${discussionCommentNode("best", isAnswer = true)},
                    "poll": {"question": "どちら", "viewerCanVote": false,
                      "options": ${nodes(option("left", 1, false), option("right", 3, true))}}""",
                )
            }

            val discussion = api().load(ref)

            assertEquals("行番号の幅", discussion.title)
            assertEquals(DiscussionCategory("qa", "Q&A", "🙏", isAnswerable = true), discussion.category)
            assertEquals(EditableBody(EditableBody.Kind.Discussion, "discussion"), discussion.body.editableBody)
            assertNull(discussion.closedAs)
            assertEquals("best", discussion.answer?.id)
            assertEquals(listOf(1, 3), discussion.poll?.options?.map { it.count })
            assertEquals(4, discussion.poll?.total)
            assertEquals(3, discussion.commentCount)
        }

    /** 理由を付けずに閉じたものは、解決したものとして見せる */
    @Test
    fun readsCloseReason() =
        runTest {
            val reasons =
                listOf("null", "\"RESOLVED\"", "\"OUTDATED\"", "\"DUPLICATE\"").map { reason ->
                    answer = {
                        discussionResponse(""", "closed": true, "stateReason": $reason""")
                    }
                    api().load(ref).closedAs
                }

            assertEquals(
                listOf(CloseReason.Resolved, CloseReason.Resolved, CloseReason.Outdated, CloseReason.Duplicate),
                reasons,
            )
        }

    /** GitHub は、後ろから読んでも、1 ページの中を古い順に返す */
    @Test
    fun readsNewestFirst() =
        runTest {
            answer = {
                discussionCommentsResponse(
                    nodes(
                        discussionCommentNode("old", replies = nodes()),
                        discussionCommentNode("new", replies = nodes()),
                        next = "before-old",
                    ),
                )
            }

            val newest = api().comments(ref, ActivityOrder.NewestFirst, after = "cursor")
            assertContains(sent.last(), "last: 30, before:")
            assertEquals(listOf("new", "old"), newest.firstPage().map { it.id })
            assertEquals("before-old", newest.next)

            val oldest = api().comments(ref, ActivityOrder.OldestFirst, after = null)
            assertContains(sent.last(), "first: 30, after:")
            assertEquals(listOf("old", "new"), oldest.firstPage().map { it.id })
        }

    @Test
    fun readsAllReplies() =
        runTest {
            answer = { body ->
                if ("replies(first: 100, after:" in body) {
                    """{"data": {"node": {"replies": ${nodes(discussionCommentNode("second"))}}}}"""
                } else {
                    val first = nodes(discussionCommentNode("first"), next = "cursor")
                    discussionCommentsResponse(nodes(discussionCommentNode("comment", replies = first)))
                }
            }

            val comment = api().comments(ref, ActivityOrder.OldestFirst, after = null).firstPage().single()

            assertEquals(listOf("first", "second"), comment.replies.map { it.id })
            // リンクが指す文を探すときに使う
            assertEquals(
                listOf("discussioncomment-comment", "discussioncomment-first", "discussioncomment-second"),
                (listOf(comment) + comment.replies).map { it.post?.anchor },
            )
        }

    /** 消したか畳んだコメントは、返事があれば、文を見せずに場所だけを残す */
    @Test
    fun keepsPlaceOfGoneComment() =
        runTest {
            val replies = nodes(discussionCommentNode("reply"), discussionCommentNode("spam", isMinimized = true))
            answer = {
                discussionCommentsResponse(
                    nodes(
                        discussionCommentNode("deleted", isDeleted = true, replies = replies),
                        discussionCommentNode("hidden", isMinimized = true, replies = nodes()),
                    ),
                )
            }

            val comment = api().comments(ref, ActivityOrder.OldestFirst, after = null).firstPage().single()

            assertEquals("deleted", comment.id)
            assertNull(comment.post)
            assertEquals(listOf("reply"), comment.replies.map { it.id })
        }

    private suspend fun api() =
        DiscussionApi(
            fakeGitHub {
                sent += it
                answer(it)
            },
        )

    private val ref = DiscussionRef("toga4", "octavo", 7)
}
