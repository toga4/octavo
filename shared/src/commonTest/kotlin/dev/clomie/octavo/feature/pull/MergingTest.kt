package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** マージのボタンを押してから、マージが終わるまで */
@OptIn(ExperimentalCoroutinesApi::class)
class MergingTest : ViewModelTest() {
    private val clean = MergeAnswer("CLEAN")
    private val blocked = MergeAnswer("BLOCKED", rules = listOf(reviewRule(approvals = 1)))
    private val bypassable = MergeAnswer("BLOCKED", rules = listOf(reviewRule(approvals = 1)), canMergeAsAdmin = true)

    /** 今の GitHub の状態 */
    private var answer = clean
    private var head = "head-1"
    private var state = "OPEN"
    private var checks = nodes()

    /** マージの失敗の理由。null なら、マージできる */
    private var refusal: String? = null

    /** マージの依頼の本文 */
    private val merges = mutableListOf<String>()
    private var reads = 0

    @Test
    fun mergesAfterConfirmation() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(MergeAction.Press)
            advanceUntilIdle()
            assertEquals(Merging.Step.Confirming, viewModel.merging.step)
            assertEquals(emptyList(), merges)
            viewModel.perform(MergeAction.Merge)
            advanceUntilIdle()

            assertEquals(listOf("""{"sha":"head-1","merge_method":"merge","bypass_rules":false}"""), merges)
            assertEquals(
                PullState.Merged,
                viewModel.state.value.pull
                    ?.state,
            )
            assertEquals(Merging(), viewModel.merging)
        }

    @Test
    fun mergesOnlyOnce() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(MergeAction.Press)
            repeat(2) { viewModel.perform(MergeAction.Merge) }
            advanceUntilIdle()

            assertEquals(1, merges.size)
        }

    @Test
    fun explainsInsteadOfMergingWhenBlocked() =
        runTest {
            answer = blocked
            val viewModel = loadedViewModel()

            viewModel.perform(MergeAction.Press)
            assertEquals(Merging.Step.Explaining, viewModel.merging.step)
            viewModel.perform(MergeAction.Merge)
            advanceUntilIdle()
            assertEquals(emptyList(), merges)

            // もう一度押すと、閉じる
            viewModel.perform(MergeAction.Press)
            assertEquals(Merging(), viewModel.merging)
        }

    /** bypass できても、鍵を開けなければマージしない */
    @Test
    fun bypassesOnlyWhenUnlocked() =
        runTest {
            answer = bypassable
            val viewModel = loadedViewModel()

            viewModel.perform(MergeAction.Press)
            viewModel.perform(MergeAction.Merge)
            advanceUntilIdle()
            assertEquals(Merging.Step.Explaining, viewModel.merging.step)
            assertEquals(emptyList(), merges)

            viewModel.perform(MergeAction.ToggleLock)
            viewModel.perform(MergeAction.Press)
            advanceUntilIdle()
            viewModel.perform(MergeAction.Merge)
            advanceUntilIdle()
            assertContains(merges.single(), """"bypass_rules":true""")
        }

    @Test
    fun neverUnlocksWithoutPermission() =
        runTest {
            answer = blocked
            val viewModel = loadedViewModel()

            viewModel.perform(MergeAction.ToggleLock)
            viewModel.perform(MergeAction.Press)
            viewModel.perform(MergeAction.Merge)
            advanceUntilIdle()

            assertEquals(emptyList(), merges)
        }

    @Test
    fun locksAgainWhenCancelled() =
        runTest {
            answer = bypassable
            val viewModel = loadedViewModel()

            viewModel.perform(MergeAction.ToggleLock)
            viewModel.perform(MergeAction.Press)
            assertTrue(viewModel.merging.isUnlocked)
            viewModel.perform(MergeAction.Leave)

            assertEquals(Merging(), viewModel.merging)
        }

    /** 概要を開いた後に、ルールが切り替わることがある */
    @Test
    fun readsRulesAgainWhenPressed() =
        runTest {
            val viewModel = loadedViewModel()
            answer = MergeAnswer("BLOCKED", rules = listOf(rule("UPDATE")))

            viewModel.perform(MergeAction.Press)
            advanceUntilIdle()
            assertEquals(Merging.Step.Explaining, viewModel.merging.step)

            answer = clean
            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            assertEquals(Merging(), viewModel.merging)
        }

    /** 鍵を開けた後に、見せていない理由が増えたら、まとめて bypass しない */
    @Test
    fun locksAgainWhenReasonsChange() =
        runTest {
            answer = bypassable
            val viewModel = loadedViewModel()

            viewModel.perform(MergeAction.ToggleLock)
            checks = nodes(checkRun("lint", "FAILURE", isRequired = true))
            viewModel.perform(MergeAction.Press)
            advanceUntilIdle()

            assertEquals(Merging(Merging.Step.Explaining), viewModel.merging)
        }

    /** 押してすぐに確かめても、読み直した結果を見てから送る */
    @Test
    fun readsAgainBeforeMerging() =
        runTest {
            answer = bypassable
            val viewModel = loadedViewModel()

            viewModel.perform(MergeAction.ToggleLock)
            viewModel.perform(MergeAction.Press)
            checks = nodes(checkRun("lint", "FAILURE", isRequired = true))
            viewModel.perform(MergeAction.Merge)
            advanceUntilIdle()

            assertEquals(emptyList(), merges)
            assertEquals(Merging(Merging.Step.Explaining), viewModel.merging)
        }

    @Test
    fun confirmsAgainAfterPush() =
        runTest {
            val viewModel = loadedViewModel()
            head = "head-2"

            viewModel.perform(MergeAction.Press)
            advanceUntilIdle()

            assertEquals(Merging(), viewModel.merging)
        }

    @Test
    fun showsReasonWhenMergeFails() =
        runTest {
            answer = bypassable
            refusal = "At least 1 approving review is required."
            val viewModel = loadedViewModel()

            viewModel.perform(MergeAction.ToggleLock)
            viewModel.perform(MergeAction.Press)
            advanceUntilIdle()
            viewModel.perform(MergeAction.Merge)
            advanceUntilIdle()

            assertEquals(refusal, viewModel.state.value.error)
            assertEquals(Merging(), viewModel.merging)
        }

    @Test
    fun readsAgainUntilGitHubKnowsMergeability() =
        runTest {
            answer = MergeAnswer("UNKNOWN")
            val viewModel = loadedViewModel()
            assertTrue(viewModel.state.value.isCheckingMerge)

            answer = clean
            advanceUntilIdle()

            assertEquals(
                true,
                viewModel.state.value.pull
                    ?.merge
                    ?.isAllowed,
            )
            assertEquals(2, reads)
        }

    @Test
    fun stopsReadingWhenMergeabilityStaysUnknown() =
        runTest {
            answer = MergeAnswer("UNKNOWN")
            val _ = loadedViewModel()
            advanceUntilIdle()

            assertEquals(11, reads)
        }

    private val PullViewModel.merging: Merging get() = state.value.merging

    private suspend fun loadedViewModel(): PullViewModel {
        val (gitHub) =
            fakeRestGitHub { request, body ->
                when {
                    request.method == HttpMethod.Put -> {
                        merges += body
                        val reason = refusal
                        if (reason == null) state = "MERGED"
                        val status = if (reason == null) "merged" else "failed"
                        respond("""{"status": "$status", "details": {"message": "${reason.orEmpty()}"}}""")
                    }

                    else -> {
                        reads++
                        val decision = if (answer.state == "BLOCKED") "REVIEW_REQUIRED" else null
                        respond(pullResponse(state, isDraft = false, decision, checks, head = head, merge = answer))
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
        val _ = viewModel.state.first { it.pull != null && it.progress == Progress() }
        return viewModel
    }
}
