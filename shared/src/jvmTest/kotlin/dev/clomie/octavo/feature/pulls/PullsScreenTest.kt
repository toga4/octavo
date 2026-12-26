package dev.clomie.octavo.feature.pulls

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.listing.RepositoryScope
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
            owner = actor.copy(name = "toga4"),
            title = "案件 $number",
            state = PullState.Open,
            author = actor,
            reviewers = emptyList(),
            unresolvedThreads = PartialCount(0, hasMore = false),
            updatedAt = Instant.parse("2026-01-10T00:00:00Z"),
        )

    private var state by mutableStateOf(
        PullsUiState(lists = PullLists(mine = (1..60).map(::item), requested = listOf(item(101), item(102)))),
    )

    private var refreshed = 0

    private fun ComposeUiTest.showPulls() =
        setContent {
            OctavoTheme {
                PullsScreen(
                    state,
                    onRefresh = { refreshed++ },
                    onChangeFilter = { state = state.copy(filter = it(state.filter)) },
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

    /** メニューを開いたまま複数を選び、札で 1 つずつ外す */
    @Test
    fun filtersByRepositories() =
        runComposeUiTest {
            val nagi = item(201).copy(ref = PullRequestRef("nagi", "api", 201), owner = actor.copy(name = "nagi"))
            state = state.copy(lists = PullLists(mine = listOf(item(1), nagi), requested = emptyList()))
            showPulls()

            onNodeWithContentDescription("organization とリポジトリで絞る").performClick()
            onNode(isToggleable() and hasText("api")).performClick()
            assertTrue(exists("案件 201"))
            assertFalse(exists("案件 1"))
            onNode(isToggleable() and hasText("octavo")).performClick()
            assertTrue(exists("案件 1"))

            // メニューの外を押すと、まずメニューが閉じる
            onNode(hasText("nagi/api")).performClick()
            onNode(isToggleable() and hasText("api")).assertDoesNotExist()
            onNode(hasText("nagi/api")).performClick()
            waitForIdle()
            assertEquals(listOf(RepositoryScope("toga4", "octavo")), state.filter.scopes)
            assertFalse(exists("案件 201"))
        }

    /** 絞って消えた PR は、隣のページにも残らない。メニューを開いている間は画面が 2 枚あり、[isShown] を使えない */
    private fun ComposeUiTest.exists(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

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
