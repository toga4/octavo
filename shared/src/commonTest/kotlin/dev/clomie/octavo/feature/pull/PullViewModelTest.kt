package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.attribute.AttributeAction
import dev.clomie.octavo.core.attribute.AttributeApis
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.bodyResponse
import dev.clomie.octavo.core.github.taskHtml
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.item.ItemControlApi
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.project.ProjectItemApi
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelationApis
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

class PullViewModelTest : ViewModelTest() {
    private var base = "main"
    private var isDraft = true
    private var mutations = 0
    private var markdown = "- [ ] a\n- [ ] b"
    private var isOffline = false
    private val requested = mutableListOf<String>()

    /** 変更を送っても、完了するまで応答を返さない */
    private var sent = CompletableDeferred(Unit)

    @Test
    fun showsNewStateAfterChange() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(PullAction.ChangeState(PullChange.Ready))

            assertEquals(
                PullState.Open,
                viewModel.state
                    .first { it.pull?.state != PullState.Draft }
                    .pull
                    ?.state,
            )
        }

    @Test
    fun sendsChangeOnlyOnce() =
        runTest {
            val viewModel = loadedViewModel()
            sent = CompletableDeferred()

            viewModel.perform(PullAction.ChangeState(PullChange.Ready))
            viewModel.state.first { it.progress.isChanging }
            // 変更の途中で画面に戻ると、読み直しも始まる
            viewModel.refresh(byUser = false)
            viewModel.perform(PullAction.ChangeState(PullChange.Ready))
            sent.complete(Unit)
            viewModel.state.first { it.progress == Progress() && it.pull?.state == PullState.Open }

            assertEquals(1, mutations)
        }

    /** 続けて押しても、前の変更を待って順に送り、どちらも残す */
    @Test
    fun togglesTasksInOrder() =
        runTest {
            val viewModel = loadedViewModel()
            sent = CompletableDeferred()

            viewModel.perform(PullAction.ToggleTask(0))
            viewModel.perform(PullAction.ToggleTask(1))
            // 応答を待たずに見せる
            assertEquals(listOf(true, true), viewModel.shownTasks())
            sent.complete(Unit)
            viewModel.state.first { it.progress == Progress() }

            assertEquals("- [x] a\n- [x] b", markdown)
            assertEquals(listOf(true, true), viewModel.shownTasks())
        }

    @Test
    fun showsCurrentBodyWhenTogglingFails() =
        runTest {
            val viewModel = loadedViewModel()
            markdown = "- [ ] 書き換えた項目"

            viewModel.perform(PullAction.ToggleTask(0))
            val failed = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertEquals(listOf(MarkdownTask(isDone = false, "書き換えた項目")), failed.pull?.body?.tasks())
        }

    /** 送れず、読み直しもできないときも、変えられなかった項目だけを元に戻す */
    @Test
    fun revertsTasksWhenOffline() =
        runTest {
            val viewModel = loadedViewModel()
            isOffline = true

            viewModel.perform(PullAction.ToggleTask(0))
            viewModel.perform(PullAction.ToggleTask(1))
            assertEquals(listOf(true, true), viewModel.shownTasks())
            val _ = viewModel.state.first { it.progress.error != null && !it.progress.isChanging }

            assertEquals(listOf(false, false), viewModel.shownTasks())
        }

    @Test
    fun setsReaction() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(PullAction.SetReaction(ReactionKind.Rocket, isOn = true))
            val done = viewModel.state.first { it.progress == Progress() }

            assertEquals(1, mutations)
            assertEquals(listOf(Reaction(ReactionKind.Rocket, 1, isMine = true)), done.pull?.reactions?.items)
        }

    /** 押すとすぐに見せ、GitHub が受け付けなかった依頼は、送った後に消す */
    @Test
    fun setsReviewers() =
        runTest {
            val viewModel = loadedViewModel()
            sent = CompletableDeferred()

            viewModel.perform(PullAction.SetReviewer(person("ren-m"), isRequested = true))
            viewModel.perform(PullAction.SetReviewer(person("toga4"), isRequested = true))
            assertEquals(listOf("ren-m", "toga4"), viewModel.shownReviewers())
            sent.complete(Unit)
            val _ = viewModel.state.first { it.progress == Progress() }
            assertEquals(listOf("ren-m"), viewModel.shownReviewers())

            viewModel.perform(PullAction.SetReviewer(person("ren-m"), isRequested = false))
            val _ = viewModel.state.first { it.progress == Progress() }
            assertEquals(emptyList(), viewModel.shownReviewers())
        }

    @Test
    fun findsReviewers() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(PullAction.FindReviewers(""))
            val found = viewModel.state.first { !it.reviewerChoices.isSearching }

            assertEquals(listOf("ren-m"), found.reviewerChoices.items.map { it.actor.name })
        }

    @Test
    fun setsAttribute() =
        runTest {
            val viewModel = loadedViewModel()
            viewModel.perform(PullAction.Attribute(AttributeAction.FindLabels))
            val found = viewModel.state.first { !it.attributeChoices.labels.isSearching }
            val label =
                found.attributeChoices.labels.items
                    .single()

            viewModel.perform(PullAction.Attribute(AttributeAction.SetLabel(label, isOn = true)))

            val done = viewModel.state.first { it.progress == Progress() && mutations == 1 }
            assertEquals(listOf(label), done.pull?.attributes?.labels)
        }

    @Test
    fun setsClosingIssue() =
        runTest {
            val viewModel = loadedViewModel()
            val issue = RelatedIssue("issue", IssueRef("toga4", "octavo", 12), "一覧を足す", IssueStatus.Basic.first())

            viewModel.perform(PullAction.SetClosingIssue(issue, isOn = true))
            assertEquals(
                listOf(issue),
                viewModel.state.value.pull
                    ?.closingIssues,
            )

            val done = viewModel.state.first { it.progress == Progress() && mutations == 1 }
            assertEquals(listOf(issue), done.pull?.closingIssues)
        }

    /** マージする先を変えると、マージできるかも変わるため、送った後に読み直す */
    @Test
    fun changesBase() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(BranchAction.SetBase("release"))
            val done = viewModel.state.first { it.pull?.base == "release" && it.progress == Progress() }

            assertEquals(1, mutations)
            assertEquals(1, done.changeCount)
        }

    /** 作った PR は、その画面を開くまで残す */
    @Test
    fun opensRevert() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(RevertAction.Create)
            val done = viewModel.state.first { it.revert != null && it.progress == Progress() }
            assertEquals(done.ref.copy(number = 43), done.revert)

            viewModel.perform(RevertAction.Opened)
            assertEquals(null, viewModel.state.value.revert)
        }

    private fun person(login: String) = Actor(login, avatarUrl = null, isPerson = true)

    private fun PullViewModel.shownReviewers() =
        state.value.pull
            ?.reviewers
            ?.map { it.actor.name }

    private fun PullViewModel.shownTasks() =
        state.value.pull
            ?.body
            ?.tasks()
            ?.map { it.isDone }

    private suspend fun loadedViewModel(): PullViewModel {
        val gitHub =
            fakeGitHub { body ->
                if (isOffline) throw IOException("接続できない")
                when {
                    "mutation" in body -> {
                        mutations++
                        sent.await()
                        change(body)
                        """{"data": {"result": {"revertPullRequest": {"number": 43}}}}"""
                    }

                    // 依頼の取り消しは REST API で送る
                    "team_reviewers" in body -> {
                        requested.clear()
                        "{}"
                    }

                    "node(id" in body -> {
                        bodyResponse(markdown)
                    }

                    "suggestedReviewerActors" in body -> {
                        CANDIDATES
                    }

                    "labels(first: 100, after" in body -> {
                        LABELS
                    }

                    else -> {
                        val requests =
                            requested.map { """{"requestedReviewer": {"__typename": "User", "login": "$it"}}""" }
                        pullResponse(
                            isDraft = isDraft,
                            base = base,
                            bodyHtml = taskHtml(markdown),
                            requests = nodes(*requests.toTypedArray()),
                        )
                    }
                }
            }
        val viewModel =
            PullViewModel(
                PullRequestRef("toga4", "octavo", 42),
                PullApi(gitHub),
                PullChoiceApis(
                    ReviewerApi(gitHub),
                    AttributeApis(gitHub),
                    RelationApis(gitHub),
                    ItemControlApi(gitHub),
                    ProjectItemApi(gitHub),
                    BranchApi(gitHub),
                ),
            )
        viewModel.refresh(byUser = false)
        viewModel.state.first { it.pull != null && it.progress == Progress() }
        return viewModel
    }

    private fun change(request: String) {
        when {
            "baseRefName" in request -> {
                base = "release"
            }

            "updatePullRequest" in request -> {
                markdown = Body.find(request)!!.groupValues[1].replace("\\n", "\n")
            }

            "markPullRequestReadyForReview" in request -> {
                isDraft = false
            }

            // GitHub は、作者への依頼を、失敗にせずに無視する
            "requestReviewsByLogin" in request -> {
                requested += Logins.find(request)!!.groupValues[1].takeIf { it != "toga4" } ?: return
            }
        }
    }

    private companion object {
        val Body = Regex(""""body":"([^"]*)"""")
        val Logins = Regex(""""userLogins":\["([^"]*)"]""")
        val CANDIDATES =
            """{"data": {"repository": {"owner": {}, "pullRequest": {},
                "collaborators": ${nodes("""{"__typename": "User", "id": "3", "login": "ren-m"}""")}}}}"""
        val LABELS =
            """{"data": {"repository": {"labels": ${nodes("""{"id": "1", "name": "bug", "color": "d73a4a"}""")}}}}"""
    }
}
