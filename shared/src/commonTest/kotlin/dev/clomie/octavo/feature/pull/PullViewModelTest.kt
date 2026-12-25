package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.bodyResponse
import dev.clomie.octavo.core.github.taskHtml
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceAction
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.serializer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PullViewModelTest : ViewModelTest() {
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
    fun findsReviewersAndLabels() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(PullAction.FindReviewers(""))
            viewModel.perform(PullAction.FindLabels)
            val found = viewModel.state.first { !it.reviewerChoices.isSearching && !it.labelChoices.isSearching }

            assertEquals(listOf("ren-m"), found.reviewerChoices.items.map { it.actor.name })
            assertEquals(listOf("bug"), found.labelChoices.items.map { it.name })
        }

    @Test
    fun setsLabel() =
        runTest {
            val viewModel = loadedViewModel()
            val label = Label("1", "bug", color = null)

            viewModel.perform(PullAction.SetLabel(label, isOn = true))
            assertEquals(
                listOf(label),
                viewModel.state.value.pull
                    ?.labels,
            )
            val _ = viewModel.state.first { it.progress == Progress() }
            assertEquals(
                listOf(label),
                viewModel.state.value.pull
                    ?.labels,
            )

            viewModel.perform(PullAction.SetLabel(label, isOn = false))
            val _ = viewModel.state.first { it.progress == Progress() }
            assertEquals(
                emptyList(),
                viewModel.state.value.pull
                    ?.labels,
            )
            assertEquals(2, mutations)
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

    /** 書き換えた文を保存すると、画面を読み直し、入力欄を閉じる */
    @Test
    fun savesEditedText() =
        runTest {
            val viewModel = loadedViewModel()
            val body = EditableBody(EditableBody.Kind.Pull, "pull")

            viewModel.perform(PullAction.Edit(SourceAction.Open(body)))
            val opened = viewModel.state.first { it.opened != null }.opened!!
            assertEquals(body, opened.body)
            val text = opened.text.copy(body = "- [x] 書き換えた項目")
            viewModel.perform(PullAction.Edit(SourceAction.Save(body, opened.text, text)))
            val done = viewModel.state.first { it.sentTo != null && it.progress == Progress() }

            assertEquals(Recipient.Source(body), done.sentTo)
            assertNull(done.opened)
            assertEquals(listOf(true), viewModel.shownTasks())
            viewModel.perform(PullAction.DraftCleared)
            assertNull(viewModel.state.value.sentTo)
        }

    private suspend fun loadedViewModel(): PullViewModel {
        val gitHub =
            fakeGitHub { body ->
                if (isOffline) throw IOException("接続できない")
                when {
                    "mutation" in body -> {
                        mutations++
                        sent.await()
                        change(body)
                        """{"data":{}}"""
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
                ReviewerApi(gitHub),
                LabelApi(gitHub),
                JsonFile(FakeFileSystem(), "/data".toPath(), "notes.json", serializer<Notes>(), Notes()),
                PeopleApi(gitHub),
            )
        viewModel.refresh(byUser = false)
        viewModel.state.first { it.pull != null && it.progress == Progress() }
        return viewModel
    }

    private fun change(request: String) {
        when {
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
