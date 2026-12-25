package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.bodyResponse
import dev.clomie.octavo.core.github.taskHtml
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IssueViewModelTest : ViewModelTest() {
    private var status = "In progress"
    private var body = "- [ ] a"
    private val comments = mutableListOf("- [ ] b")
    private var isOffline = false
    private var error: String? = null
    private val sent = mutableListOf<String>()

    @Test
    fun setsStatus() =
        runTest {
            val viewModel = viewModel()
            val issue = viewModel.load()

            // 今の状態を選んでも、送らない
            viewModel.perform(IssueAction.SetStatus(issue.status))
            viewModel.perform(IssueAction.SetStatus(issue.statusChoices.first { it.name == "Done" }))
            val done = viewModel.state.first { it.progress == Progress() && it.issue?.status?.name == "Done" }

            assertEquals(true, done.issue?.status?.isClosed)
            assertContains(sent.single(), "setIssueStatus")
        }

    @Test
    fun keepsStatusWhenOffline() =
        runTest {
            val viewModel = viewModel()
            val issue = viewModel.load()
            isOffline = true

            viewModel.perform(IssueAction.SetStatus(issue.statusChoices.first { it.name == "Done" }))
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertEquals("In progress", failed.issue?.status?.name)
        }

    /** 本文とコメントのチェックボックスを、それぞれの編集で送る */
    @Test
    fun togglesTasks() =
        runTest {
            val viewModel = viewModel()
            val issue = viewModel.load()

            viewModel.perform(IssueAction.ToggleTask(issue.body, index = 0))
            viewModel.perform(IssueAction.ToggleTask(issue.comments.single(), index = 0))
            assertEquals(listOf(true, true), viewModel.shownTasks())
            val _ = viewModel.state.first { it.progress == Progress() }

            assertContains(sent[0], """"input":{"id":"issue","body":"- [x] a"}""")
            assertContains(sent[1], "updateIssueComment")
            assertEquals(listOf(true, true), viewModel.shownTasks())
        }

    @Test
    fun revertsTaskWhenOffline() =
        runTest {
            val viewModel = viewModel()
            val issue = viewModel.load()
            isOffline = true

            viewModel.perform(IssueAction.ToggleTask(issue.body, index = 0))
            assertEquals(listOf(true, false), viewModel.shownTasks())
            val _ = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertEquals(listOf(false, false), viewModel.shownTasks())
        }

    @Test
    fun setsReaction() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            viewModel.perform(IssueAction.SetReaction("issue", ReactionKind.Heart, isOn = true))

            assertEquals(
                listOf(Reaction(ReactionKind.Heart, 1, isMine = true)),
                viewModel.state.value.issue
                    ?.body
                    ?.reactions
                    ?.items,
            )
            val _ = viewModel.state.first { it.progress == Progress() }
            assertContains(sent.single(), """"subjectId":"issue","content":"HEART"""")
        }

    @Test
    fun sendsAndShowsComment() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            viewModel.perform(IssueAction.Send(" \n"))
            viewModel.perform(IssueAction.Send("  直しました\n"))
            val done = viewModel.state.first { it.progress == Progress() && it.sentTo != null }

            // 前後の空白と、空白だけの文は送らない
            assertContains(sent.single(), """"input":{"subjectId":"issue","body":"直しました"}""")
            assertEquals(Recipient.Whole, done.sentTo)
            assertEquals(2, done.issue?.comments?.size)
            viewModel.perform(IssueAction.DraftCleared)
            assertNull(viewModel.state.value.sentTo)
        }

    /** 送れなければ書いた文を残し、送った後の読み直しだけが失敗したときは、もう一度送らせない */
    @Test
    fun keepsDraftOnlyWhenSendingFails() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            isOffline = true
            viewModel.perform(IssueAction.Send("直しました"))
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }
            assertNull(failed.sentTo)

            isOffline = false
            error = "rate limited"
            viewModel.perform(IssueAction.Send("直しました"))
            val sent = viewModel.state.first { it.progress.error == "rate limited" && !it.progress.isChanging }
            assertEquals(Recipient.Whole, sent.sentTo)
        }

    @Test
    fun findsPeopleToMention() =
        runTest {
            val viewModel = viewModel()
            viewModel.load()

            viewModel.perform(IssueAction.FindPeople(""))

            val found = viewModel.state.first { it.people.size == 2 }
            assertEquals(listOf("hana-k", "ren-m"), found.people.map { it.login })
        }

    @IgnorableReturnValue
    private suspend fun IssueViewModel.load(): Issue {
        refresh(byUser = false)
        return state.first { it.issue != null && it.progress == Progress() }.issue!!
    }

    /** 本文と 1 つ目のコメントの、1 つ目のチェックボックス */
    private fun IssueViewModel.shownTasks(): List<Boolean> {
        val issue = state.value.issue!!
        return listOf(issue.body, issue.comments.first()).map { it.isFirstTaskDone() }
    }

    private fun Post.isFirstTaskDone() = body.tasks().first().isDone

    private suspend fun viewModel(): IssueViewModel {
        val gitHub =
            fakeGitHub { request ->
                if (isOffline) throw IOException("接続できない")
                when {
                    "mutation" in request -> {
                        change(request)
                        """{"data": {}}"""
                    }

                    error != null -> {
                        """{"errors": [{"message": "$error"}]}"""
                    }

                    "participants" in request -> {
                        RELATED
                    }

                    "planningStatuses" in request -> {
                        statusResponse(status)
                    }

                    "node(id" in request -> {
                        bodyResponse(if (""""id":"issue"""" in request) body else comments.first())
                    }

                    else -> {
                        issueResponse(bodyHtml = taskHtml(body), comments = commentNodes())
                    }
                }
            }
        return IssueViewModel(IssueRef("toga4", "octavo", 12), IssueApi(gitHub), PeopleApi(gitHub))
    }

    private fun change(request: String) {
        sent += request
        val text = Body.find(request)?.groupValues?.get(1)
        when {
            "setIssueStatus" in request -> status = StatusId.find(request)!!.groupValues[1]
            "updateIssueComment" in request -> comments[0] = text!!
            "updateIssue(" in request -> body = text!!
            "addComment" in request -> comments += text!!
        }
    }

    private fun commentNodes(): String {
        val all =
            comments.mapIndexed { index, text ->
                commentNode("comment-$index", if (index == 0) taskHtml(text) else text, canUpdate = true)
            }
        return nodes(*all.toTypedArray())
    }

    private companion object {
        val Body = Regex(""""body":"([^"]*)"""")
        val StatusId = Regex(""""statusId":"([^"]*)"""")
        const val RELATED =
            """{"data": {"viewer": {"login": "me"}, "repository": {"issueOrPullRequest": {"__typename": "Issue",
                "author": {"login": "hana-k"}, "participants": {"nodes": []}, "assignees": {"nodes": [{"login": "ren-m"}]}},
                "mentionableUsers": {"nodes": []}}}}"""
    }
}
