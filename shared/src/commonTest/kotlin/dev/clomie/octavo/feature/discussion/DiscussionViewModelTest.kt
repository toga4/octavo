package dev.clomie.octavo.feature.discussion

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.discussion.CloseReason
import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.github.DeletableComment
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class DiscussionViewModelTest : ViewModelTest() {
    private val settings =
        savedFile(serializer<DisplaySettings>(), DisplaySettings(activityOrder = ActivityOrder.OldestFirst))
    private val sent = mutableListOf<String>()

    /** Discussion の応答に付け足す項目 */
    private var more = ""

    /** 答えに選ばれているコメントの ID */
    private var answered: String? = null

    /** 今のカテゴリで、コメントを答えに選べる */
    private var isAnswerable = true

    /** コメントの ID と、そこに付いた返事の ID。古い順 */
    private val comments = mutableListOf("a" to listOf("a1", "a2"), "b" to emptyList())

    @Test
    fun showsRepliesUnderComment() =
        runTest {
            val state = loaded().state.value

            assertEquals("行番号の幅", state.discussion?.title)
            assertEquals(listOf("a", "a1", "a2", "b"), state.rows.map { it.comment.id })
            assertEquals(listOf(false, true, true, false), state.rows.map { it.isReply })
            // 返事のボタンは、続く返事のいちばん下に 1 つだけ置く
            assertEquals(
                listOf("a" to "a2", "b" to "b"),
                state.rows.filter { it.isLast }.map { it.threadId to it.comment.id },
            )
        }

    @Test
    fun sendsReply() =
        runTest {
            val viewModel = loaded()
            assertEquals(
                "a2",
                viewModel.state.value
                    .postToReply(Recipient.Thread("a"))
                    ?.id,
            )

            viewModel.perform(DiscussionAction.Send(Recipient.Thread("a"), " 直します "))
            comments[0] = "a" to listOf("a1", "a2", "a3")
            advanceUntilIdle()

            val request = sent.single { "addDiscussionComment" in it }
            assertContains(request, """"replyToId":"a"""")
            assertContains(request, """"body":"直します"""")
            val state = viewModel.state.value
            assertEquals(Recipient.Thread("a"), state.sentTo)
            assertEquals(listOf("a", "a1", "a2", "a3", "b"), state.rows.map { it.comment.id })
        }

    @Test
    fun sendsComment() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(DiscussionAction.Send(Recipient.Whole, "試しました"))
            comments += "c" to emptyList()
            advanceUntilIdle()

            assertEquals(false, "replyToId" in sent.single { "addDiscussionComment" in it }.substringAfter("variables"))
            assertEquals(
                "c",
                viewModel.state.value.newestComment
                    ?.id,
            )
        }

    /** 並び順を変えても、返事は書いた順のままにする */
    @Test
    fun arrangesComments() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(DiscussionAction.Arrange(ActivityOrder.NewestFirst))
            advanceUntilIdle()

            assertEquals(
                listOf("b", "a", "a1", "a2"),
                viewModel.state.value.rows
                    .map { it.comment.id },
            )
        }

    /** 返事のリアクションも、GitHub の応答を待たずに見せる */
    @Test
    fun reactsToReply() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(DiscussionAction.SetReaction("a1", ReactionKind.Heart, isOn = true))

            assertEquals(
                listOf(Reaction(ReactionKind.Heart, 1, isMine = true)),
                viewModel.state.value
                    .postOf("a1")
                    ?.reactions
                    ?.items,
            )
            advanceUntilIdle()
            assertContains(sent.single { "addReaction" in it }, """"subjectId":"a1"""")
        }

    /** Discussion とコメントの賛成を、GitHub の応答を待たずに見せる */
    @Test
    fun setsUpvotes() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(DiscussionAction.SetUpvoted("discussion", isOn = false))
            viewModel.perform(DiscussionAction.SetUpvoted("a1", isOn = true))

            val state = viewModel.state.value
            assertEquals(Upvotes(3, isMine = false, canVote = true), state.discussion?.upvotes)
            assertEquals(Upvotes(2, isMine = true, canVote = true), state.commentOf("a1").upvotes)
            advanceUntilIdle()
            assertContains(change("removeUpvote"), """"subjectId":"discussion"""")
            assertContains(change("addUpvote"), """"subjectId":"a1"""")
        }

    @Test
    fun votesInPoll() =
        runTest {
            val options =
                listOf("on", "off").map {
                    """{"id": "$it", "option": "$it", "totalVoteCount": 2, "viewerHasVoted": false}"""
                }
            more =
                """, "poll": {"question": "どちら", "viewerCanVote": true, "options": ${nodes(*options.toTypedArray())}}"""
            val viewModel = loaded()

            viewModel.perform(DiscussionAction.VoteInPoll("off"))

            val poll =
                viewModel.state.value.discussion
                    ?.poll
            assertEquals(false, poll?.canVote)
            assertEquals(listOf(2 to false, 3 to true), poll?.options?.map { it.count to it.isMine })
            advanceUntilIdle()
            assertContains(change("addDiscussionPollVote"), """"pollOptionId":"off"""")
        }

    @Test
    fun closesAndReopens() =
        runTest {
            val viewModel = loaded()
            // 今の状態を選んでも、何も送らない
            viewModel.perform(DiscussionAction.SetClosed(null))
            advanceUntilIdle()
            assertEquals(emptyList(), sent.filter { "mutation" in it })

            more = """, "closed": true, "stateReason": "OUTDATED""""
            viewModel.perform(DiscussionAction.SetClosed(CloseReason.Outdated))
            advanceUntilIdle()
            assertContains(change("closeDiscussion"), """"reason":"OUTDATED"""")
            assertEquals(
                CloseReason.Outdated,
                viewModel.state.value.discussion
                    ?.closedAs,
            )

            more = ""
            viewModel.perform(DiscussionAction.SetClosed(null))
            advanceUntilIdle()
            assertContains(change("reopenDiscussion"), """"discussionId":"discussion"""")
            assertNull(
                viewModel.state.value.discussion
                    ?.closedAs,
            )
        }

    /** 本文の下の答えは、GitHub の応答を待たずに見せる。一覧の印は、送った後に読み直す */
    @Test
    fun setsAnswer() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(DiscussionAction.SetAnswer(viewModel.state.value.commentOf("b"), isOn = true))
            assertEquals(
                "b",
                viewModel.state.value.discussion
                    ?.answer
                    ?.id,
            )
            answered = "b"
            more = """, "answer": ${discussionCommentNode("b", isAnswer = true)}"""
            advanceUntilIdle()
            assertContains(change("markDiscussionCommentAsAnswer"), """"id":"b"""")
            assertEquals(
                "b",
                viewModel.state.value.discussion
                    ?.answer
                    ?.id,
            )
            assertEquals(
                true,
                viewModel.state.value
                    .commentOf("b")
                    .isAnswer,
            )

            viewModel.perform(DiscussionAction.SetAnswer(viewModel.state.value.commentOf("b"), isOn = false))
            answered = null
            more = ""
            advanceUntilIdle()
            assertContains(change("unmarkDiscussionCommentAsAnswer"), """"id":"b"""")
            assertNull(
                viewModel.state.value.discussion
                    ?.answer,
            )
            assertEquals(
                false,
                viewModel.state.value
                    .commentOf("b")
                    .isAnswer,
            )
        }

    @Test
    fun deletesComment() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(DiscussionAction.DeleteComment(DeletableComment(DeletableComment.Kind.Discussion, "b")))
            comments.removeLast()
            advanceUntilIdle()

            assertContains(change("deleteDiscussionComment"), """"id":"b"""")
            assertEquals(
                listOf("a", "a1", "a2"),
                viewModel.state.value.rows
                    .map { it.comment.id },
            )
        }

    /** 無くなったものを読み直すと失敗するため、読み直さずに画面を閉じる */
    @Test
    fun deletesDiscussion() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(DiscussionAction.Delete)
            advanceUntilIdle()

            assertContains(sent.last(), "deleteDiscussion(")
            assertEquals(true, viewModel.state.value.isGone)
        }

    @Test
    fun choosesCategoryAndLabel() =
        runTest {
            val viewModel = loaded()
            viewModel.perform(DiscussionAction.FindCategories)
            viewModel.perform(DiscussionAction.FindLabels)
            advanceUntilIdle()
            val category =
                viewModel.state.value.choices.categories.items
                    .single()
            val label =
                viewModel.state.value.choices.labels.items
                    .single()
            assertEquals(DiscussionCategory("ideas", "Ideas", "💡", isAnswerable = false), category)

            viewModel.perform(DiscussionAction.SetCategory(category))
            viewModel.perform(DiscussionAction.SetLabel(label, isOn = true))

            assertEquals(
                category,
                viewModel.state.value.discussion
                    ?.category,
            )
            assertEquals(
                listOf(label),
                viewModel.state.value.discussion
                    ?.labels,
            )
            advanceUntilIdle()
            assertContains(change("updateDiscussion"), """"categoryId":"ideas"""")
            assertContains(change("addLabelsToLabelable"), """"labelableId":"discussion"""")
        }

    /** コメントを答えに選べるかは、カテゴリで決まる。一覧に、前のカテゴリの印とメニューを残さない */
    @Test
    fun readsCommentsAfterCategory() =
        runTest {
            answered = "a"
            val viewModel = loaded()
            assertEquals(
                true,
                viewModel.state.value
                    .commentOf("a")
                    .isAnswer,
            )
            assertEquals(
                true,
                viewModel.state.value
                    .commentOf("b")
                    .canSetAnswer,
            )

            val ideas = DiscussionCategory("ideas", "Ideas", "💡", isAnswerable = false)
            viewModel.perform(DiscussionAction.SetCategory(ideas))
            answered = null
            isAnswerable = false
            advanceUntilIdle()

            assertEquals(
                false,
                viewModel.state.value
                    .commentOf("a")
                    .isAnswer,
            )
            assertEquals(
                false,
                viewModel.state.value
                    .commentOf("b")
                    .canSetAnswer,
            )
        }

    /** 賛成を送っている途中に答えを選んでも、続けて送る */
    @Test
    fun setsAnswerAfterUpvote() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(DiscussionAction.SetUpvoted("b", isOn = true))
            viewModel.perform(DiscussionAction.SetAnswer(viewModel.state.value.commentOf("b"), isOn = true))
            advanceUntilIdle()

            assertContains(change("addUpvote"), """"subjectId":"b"""")
            assertContains(change("markDiscussionCommentAsAnswer"), """"id":"b"""")
        }

    /** 送った [name] の mutation */
    private fun change(name: String): String = sent.single { "mutation" in it && Regex("\\b$name\\(") in it }

    private fun DiscussionUiState.commentOf(id: String) = rows.first { it.comment.id == id }.comment

    private suspend fun TestScope.loaded(): DiscussionViewModel {
        val gitHub =
            fakeGitHub { body ->
                sent += body
                when {
                    "mutation" in body -> """{"data": {"result": {"clientMutationId": null}}}"""
                    "discussionCategories(" in body -> CATEGORIES
                    "labels(first: 100, after:" in body -> LABELS
                    "comments(last: 30" in body || "comments(first: 30" in body -> commentsResponse()
                    else -> discussionResponse(more)
                }
            }
        return DiscussionViewModel(
            DiscussionRef("toga4", "octavo", 7),
            DiscussionApis(gitHub),
            settings,
        ).also {
            it.refresh(byUser = false)
            advanceUntilIdle()
        }
    }

    private fun commentsResponse(): String {
        val nodes =
            comments.map { (id, replies) ->
                discussionCommentNode(
                    id,
                    isAnswer = id == answered,
                    canMark = isAnswerable && id != answered,
                    replies = nodes(*replies.map { discussionCommentNode(it) }.toTypedArray()),
                )
            }
        return discussionCommentsResponse(nodes(*nodes.toTypedArray()))
    }

    private companion object {
        const val CATEGORIES =
            """{"data": {"repository": {"discussionCategories": {"pageInfo": {"hasNextPage": false, "endCursor": null},
                "nodes": [{"id": "ideas", "name": "Ideas", "emojiHTML": "<div>💡</div>", "isAnswerable": false}]}}}}"""
        const val LABELS =
            """{"data": {"repository": {"labels": {"pageInfo": {"hasNextPage": false, "endCursor": null},
                "nodes": [{"id": "look", "name": "見た目", "color": "a2eeef"}]}}}}"""
    }
}
