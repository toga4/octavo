package dev.clomie.octavo.feature.pulls

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class PullRowTest {
    private val now = Instant.parse("2026-01-10T00:00:00Z")

    private fun ComposeUiTest.showRow(
        isDraft: Boolean,
        checks: CheckSummary = CheckSummary(emptyList(), running = 0, passed = 0),
    ) = setContent {
        OctavoTheme {
            PullRow(
                item =
                    PullItem(
                        id = "1",
                        ref = PullRequestRef("toga4", "octavo", 42),
                        owner = Actor("toga4", avatarUrl = null, isPerson = true),
                        title = "差分を読みやすくする",
                        state = if (isDraft) PullState.Draft else PullState.Open,
                        author = Actor("hana-k", avatarUrl = null, isPerson = true),
                        reviewers = emptyList(),
                        unresolvedThreads = PartialCount(0, hasMore = false),
                        updatedAt = now,
                    ),
                status = PullStatus(1, 0, checks),
                showAuthor = false,
                noteCount = 0,
                now = now,
                onClick = {},
            )
        }
    }

    @Test
    fun showsStateByIconWithoutText() =
        runComposeUiTest {
            showRow(isDraft = true)

            onNodeWithContentDescription("Draft", useUnmergedTree = true).assertExists()
            assertEquals(0, onAllNodesWithText("Draft", useUnmergedTree = true).fetchSemanticsNodes().size)
        }

    @Test
    fun showsOpenState() =
        runComposeUiTest {
            showRow(isDraft = false)

            onNodeWithContentDescription("Open", useUnmergedTree = true).assertExists()
            onNodeWithContentDescription("Draft", useUnmergedTree = true).assertDoesNotExist()
        }

    @Test
    fun putsChecksRightAfterRepository() =
        runComposeUiTest {
            showRow(isDraft = false, CheckSummary(failed = listOf("lint"), running = 0, passed = 3))

            val repository = onNodeWithText("octavo #42", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val mark =
                onNodeWithContentDescription("Failed checks", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val name = onNodeWithText("lint", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val stats = onNodeWithText("+1 -0", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue(repository.right <= mark.left, "印が repo の前にある")
            assertTrue(mark.right <= name.left, "失敗したチェックの名前が、印の後ろに続いていない")
            assertTrue(name.right <= stats.left, "失敗したチェックの名前が、追加と削除の数の前にない")
            assertEquals(12f, mark.width, absoluteTolerance = 0.5f)
        }

    /** 成功と実行中は、対応が要らないため示さない。成功の印は、レビューの承認と見間違える */
    @Test
    fun showsNoMarkUnlessChecksFail() =
        runComposeUiTest {
            showRow(isDraft = false, CheckSummary(emptyList(), running = 1, passed = 3))

            // 印は、PR の状態のアイコンだけになる
            assertEquals(
                listOf("Open"),
                onAllNodes(
                    SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription),
                    useUnmergedTree = true,
                ).fetchSemanticsNodes()
                    .flatMap { it.config[SemanticsProperties.ContentDescription] },
            )
        }
}
