package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.attribute.Attributes
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** マージの方法の選択と、予約の切り替え */
@OptIn(ExperimentalTestApi::class)
class MergeButtonTest {
    private var status by mutableStateOf(
        MergeStatus(emptyList(), canBypass = false, MergeMethod.Merge, MergeMethod.entries),
    )
    private var merging by mutableStateOf(Merging(Merging.Step.Confirming))
    private val performed = mutableListOf<PullAction>()

    @Test
    fun choosesMethodToMerge() =
        runComposeUiTest {
            show()
            onNodeWithText("Merge into ").assertExists()

            chooseMethod("Squash and merge")

            waitForOne(hasText("Squash and merge into "))
            assertEquals(listOf<PullAction>(MergeAction.ChooseMethod(MergeMethod.Squash)), performed)
        }

    @Test
    fun hidesMenuWithoutChoice() =
        runComposeUiTest {
            status = status.copy(methods = listOf(MergeMethod.Merge))
            show()

            onNodeWithContentDescription(METHODS).assertDoesNotExist()
        }

    /** 方法を選ぶ「∨」を押しても、予約はしない。予約した後は、その方法を見せるだけにする */
    @Test
    fun choosesMethodBeforeReserving() =
        runComposeUiTest {
            status = status.copy(blockers = listOf(MergeBlocker.Unexplained), autoMerge = AutoMerge(isOn = false))
            merging = Merging(Merging.Step.Explaining)
            show()
            onNode(isToggleable()).assertIsOff()

            chooseMethod("Rebase and merge")
            waitForOne(hasText("Auto-merge (rebase)"))
            onNode(isToggleable()).performClick()

            assertEquals(
                listOf<PullAction>(MergeAction.ChooseMethod(MergeMethod.Rebase), MergeAction.SetAutoMerge(isOn = true)),
                performed,
            )
            status = status.copy(autoMerge = AutoMerge(isOn = true, method = MergeMethod.Squash))
            waitForOne(hasText("Auto-merge (squash)"))
            onNode(isToggleable()).assertIsOn()
            onNodeWithContentDescription(METHODS).assertDoesNotExist()
        }

    private fun ComposeUiTest.chooseMethod(name: String) {
        onNodeWithContentDescription(METHODS).performClick()
        waitForOne(hasText(name))
        onNodeWithText(name).performClick()
    }

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme {
                val pull = PULL.copy(merge = status)
                val onPerform = { action: PullAction ->
                    performed += action
                    if (action is MergeAction.ChooseMethod) merging = merging.copy(chosenMethod = action.method)
                }
                if (merging.step == Merging.Step.Confirming) {
                    MergeConfirmation(pull, merging, isChanging = false, onPerform)
                } else {
                    Box { MergeReasons(pull, merging, onPerform, {}, {}, {}, {}) }
                }
            }
        }

    private companion object {
        const val METHODS = "Choose a merge method"
        val PULL =
            Pull(
                id = "pull-1",
                ref = PullRequestRef("toga4", "octavo", 42),
                title = "Title",
                body = emptyList(),
                reactions = Reactions("pull-1", emptyList(), canReact = false),
                state = PullState.Open,
                author = Actor.Ghost,
                createdAt = Instant.DISTANT_PAST,
                head = "line-display",
                base = "main",
                headBranch = HeadBranch(id = "head-ref"),
                additions = 1,
                deletions = 1,
                changedFiles = 1,
                checks = CheckSummary(emptyList(), running = 0, passed = 1),
                reviewers = emptyList(),
                isReviewSatisfied = null,
                unresolvedThreads = PartialCount(0),
                commits = 1,
                attributes = Attributes(),
                canUpdate = true,
                isMine = true,
                headCommit = "head",
            )
    }
}
