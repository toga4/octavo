package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.bodyResponse
import dev.clomie.octavo.core.github.taskHtml
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.reaction.Reaction
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.serializer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals

class PullViewModelTest : ViewModelTest() {
    private var isDraft = true
    private var mutations = 0
    private var markdown = "- [ ] a\n- [ ] b"
    private var isOffline = false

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

    private fun PullViewModel.shownTasks() =
        state.value.pull
            ?.body
            ?.tasks()
            ?.map { it.isDone }

    private suspend fun loadedViewModel(): PullViewModel {
        val gitHub =
            fakeGitHub { body ->
                if (isOffline) throw IOException("接続できない")
                if ("updatePullRequest" in body) {
                    sent.await()
                    markdown = Body.find(body)!!.groupValues[1].replace("\\n", "\n")
                    """{"data":{}}"""
                } else if ("node(id" in body) {
                    bodyResponse(markdown)
                } else if ("mutation" in body) {
                    mutations++
                    sent.await()
                    isDraft = false
                    """{"data":{"markPullRequestReadyForReview":{}}}"""
                } else {
                    pullResponse(isDraft = isDraft, bodyHtml = taskHtml(markdown))
                }
            }
        val viewModel =
            PullViewModel(
                PullRequestRef("toga4", "octavo", 42),
                PullApi(gitHub),
                JsonFile(FakeFileSystem(), "/data".toPath(), "notes.json", serializer<Notes>(), Notes()),
            )
        viewModel.refresh(byUser = false)
        viewModel.state.first { it.pull != null && it.progress == Progress() }
        return viewModel
    }

    private companion object {
        val Body = Regex(""""body":"([^"]*)"""")
    }
}
