package dev.clomie.octavo.feature.discussion

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.mention.PeopleApi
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

@OptIn(ExperimentalCoroutinesApi::class)
class DiscussionViewModelTest : ViewModelTest() {
    private val settings =
        savedFile(serializer<DisplaySettings>(), DisplaySettings(activityOrder = ActivityOrder.OldestFirst))
    private val sent = mutableListOf<String>()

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

    private suspend fun TestScope.loaded(): DiscussionViewModel {
        val gitHub =
            fakeGitHub { body ->
                sent += body
                when {
                    "mutation" in body -> """{"data": {"result": {"clientMutationId": null}}}"""
                    "comments(last: 30" in body || "comments(first: 30" in body -> commentsResponse()
                    else -> discussionResponse()
                }
            }
        return DiscussionViewModel(
            DiscussionRef("toga4", "octavo", 7),
            DiscussionApi(gitHub),
            PeopleApi(gitHub),
            settings,
        ).also {
            it.refresh(byUser = false)
            advanceUntilIdle()
        }
    }

    private fun commentsResponse(): String {
        val nodes =
            comments.map { (id, replies) ->
                discussionCommentNode(id, replies = nodes(*replies.map { discussionCommentNode(it) }.toTypedArray()))
            }
        return discussionCommentsResponse(nodes(*nodes.toTypedArray()))
    }
}
