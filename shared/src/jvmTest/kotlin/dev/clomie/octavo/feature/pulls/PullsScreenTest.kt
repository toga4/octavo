package dev.clomie.octavo.feature.pulls

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

/** 種類を左右のスライドで切り替えても、種類ごとの位置が残る */
@OptIn(ExperimentalTestApi::class)
class PullsScreenTest {
    private val actor = Actor("hana-k", avatarUrl = null, isPerson = true)

    private fun item(number: Int) =
        PullItem(
            id = "$number",
            ref = PullRequestRef("toga4", "octavo", number),
            title = "案件 $number",
            isDraft = false,
            author = actor,
            reviewers = emptyList(),
            unresolvedThreads = PartialCount(0, hasMore = false),
            updatedAt = Instant.parse("2026-01-10T00:00:00Z"),
        )

    private val state =
        PullsUiState(lists = PullLists(mine = (1..60).map(::item), requested = listOf(item(101), item(102))))

    private var refreshed = 0

    private fun ComposeUiTest.showPulls() =
        setContent {
            OctavoTheme {
                PullsScreen(
                    state,
                    onRefresh = { refreshed++ },
                    onOpenPull = {},
                    onOpenSettings = {},
                    Modifier.size(412.dp, 800.dp),
                )
            }
        }

    @Test
    fun switchesListBySwipe() =
        runComposeUiTest {
            showPulls()

            onRoot().performTouchInput { swipeLeft() }

            waitForIdle()
            onNodeWithText("レビュー依頼", substring = true).assertIsSelected()
            assertTrue(isShown("案件 101"))
            assertFalse(isShown("案件 2"))
        }

    @Test
    fun keepsPositionOfEachList() =
        runComposeUiTest {
            showPulls()
            onAllLists().performScrollToIndex(40)
            waitForIdle()

            onRoot().performTouchInput { swipeLeft() }
            waitForIdle()
            onRoot().performTouchInput { swipeRight() }
            waitForIdle()

            assertTrue(isShown("案件 41"))
            assertFalse(isShown("案件 2"))
        }

    /** 一覧の先頭から引き下げると更新する。横のスライドでは更新しない */
    @Test
    fun refreshesByPullingListDown() =
        runComposeUiTest {
            showPulls()

            onRoot().performTouchInput { swipeLeft() }
            waitForIdle()
            assertEquals(0, refreshed)
            onRoot().performTouchInput { swipeRight() }
            waitForIdle()
            onAllLists().performTouchInput { swipeDown() }

            waitForIdle()
            assertEquals(1, refreshed)
        }

    /** 隣のページは、画面の外に組み立てたままのことがあるため、画面の中にあるかを調べる */
    private fun ComposeUiTest.isShown(text: String): Boolean {
        val screen = onRoot().fetchSemanticsNode().boundsInRoot
        return onAllNodesWithText(text).fetchSemanticsNodes().any { it.boundsInRoot.overlaps(screen) }
    }

    private fun ComposeUiTest.onAllLists() =
        onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and
                SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex),
        )
}
