package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.attribute.AttributeApis
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.item.ItemControlApi
import dev.clomie.octavo.core.project.ProjectItemApi
import dev.clomie.octavo.core.relation.RelationApis
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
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

    /** 予約と、その取り消しの依頼 */
    private val reservations = mutableListOf<String>()

    /** 予約を断る理由。null なら、受け付ける */
    private var autoMergeRefusal: String? = null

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

    /** 選び直した方法でマージする。やめると、初めの方法に戻す */
    @Test
    fun mergesWithChosenMethod() =
        runTest {
            answer = MergeAnswer("CLEAN", methods = setOf("MERGE", "SQUASH", "REBASE"))
            val viewModel = loadedViewModel()

            viewModel.perform(MergeAction.Press)
            viewModel.perform(MergeAction.ChooseMethod(MergeMethod.Rebase))
            viewModel.perform(MergeAction.Leave)
            assertEquals(null, viewModel.merging.chosenMethod)
            viewModel.perform(MergeAction.Press)
            viewModel.perform(MergeAction.ChooseMethod(MergeMethod.Squash))
            advanceUntilIdle()
            viewModel.perform(MergeAction.Merge)
            advanceUntilIdle()

            assertContains(merges.single(), """"merge_method":"squash"""")
        }

    /** 予約しても吹き出しは閉じず、同じ所で取り消せる */
    @Test
    fun reservesAndCancels() =
        runTest {
            answer = reservable()
            val viewModel = loadedViewModel()

            viewModel.perform(MergeAction.Press)
            viewModel.perform(MergeAction.ChooseMethod(MergeMethod.Squash))
            viewModel.perform(MergeAction.SetAutoMerge(isOn = true))
            // GitHub の応答を待たずに見せる
            assertEquals(AutoMerge(isOn = true, method = MergeMethod.Squash), viewModel.autoMerge)
            advanceUntilIdle()
            assertContains(reservations.single(), "enablePullRequestAutoMerge(input")
            assertContains(
                reservations.single(),
                """"input":{"pullRequestId":"pull-1","expectedHeadOid":"head-1","mergeMethod":"SQUASH"}""",
            )
            assertEquals(Merging.Step.Explaining, viewModel.merging.step)

            viewModel.perform(MergeAction.SetAutoMerge(isOn = false))
            advanceUntilIdle()
            assertContains(reservations.last(), "disablePullRequestAutoMerge(input")
            assertContains(reservations.last(), """"input":{"pullRequestId":"pull-1"}""")
            assertEquals(AutoMerge(isOn = false), viewModel.autoMerge)
        }

    /** 予約したときに条件がそろっていれば、GitHub はすぐにマージする */
    @Test
    fun readsAgainAfterReserving() =
        runTest {
            answer = reservable()
            val viewModel = loadedViewModel()
            viewModel.perform(MergeAction.Press)
            advanceUntilIdle()

            state = "MERGED"
            viewModel.perform(MergeAction.SetAutoMerge(isOn = true))
            advanceUntilIdle()

            assertEquals(
                PullState.Merged,
                viewModel.state.value.pull
                    ?.state,
            )
            assertEquals(Merging(), viewModel.merging)
        }

    @Test
    fun showsReasonWhenReservationIsRefused() =
        runTest {
            answer = reservable()
            autoMergeRefusal = "Pull request is in clean status"
            val viewModel = loadedViewModel()

            viewModel.perform(MergeAction.Press)
            viewModel.perform(MergeAction.SetAutoMerge(isOn = true))
            advanceUntilIdle()

            assertEquals(autoMergeRefusal, viewModel.state.value.error)
            assertEquals(AutoMerge(isOn = false), viewModel.autoMerge)
        }

    private fun reservable(method: String? = null) =
        MergeAnswer(
            "BLOCKED",
            methods = setOf("MERGE", "SQUASH"),
            allowsAutoMerge = true,
            autoMergeMethod = method,
            rules = listOf(reviewRule(approvals = 1)),
        )

    private val PullViewModel.autoMerge: AutoMerge? get() =
        state.value.pull
            ?.merge
            ?.autoMerge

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

                    "AutoMerge(input" in body -> {
                        reservations += body
                        val method = Regex(""""mergeMethod":"(\w+)"""").find(body)?.groupValues?.get(1)
                        if (autoMergeRefusal == null) answer = reservable(method)
                        val errors = autoMergeRefusal?.let { """, "errors": [{"message": "$it"}]""" }.orEmpty()
                        respond("""{"data": {}$errors}""")
                    }

                    request.url.encodedPath.endsWith("/artifacts") -> {
                        respond("[]")
                    }

                    "projectItems" in body -> {
                        respond("""{"data": {"repository": {"issueOrPullRequest": {}}}}""")
                    }

                    else -> {
                        if ("mergeStateStatus" in body) reads++
                        val decision = if (answer.state == "BLOCKED") "REVIEW_REQUIRED" else null
                        respond(pullResponse(state, isDraft = false, decision, checks, head = head, merge = answer))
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
        val _ = viewModel.state.first { it.pull != null && it.progress == Progress() }
        return viewModel
    }
}
