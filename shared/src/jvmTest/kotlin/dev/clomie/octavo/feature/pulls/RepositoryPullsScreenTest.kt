package dev.clomie.octavo.feature.pulls

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.listing.ItemFilter
import dev.clomie.octavo.core.listing.ItemListing
import dev.clomie.octavo.core.listing.ItemState
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.QueryResult
import dev.clomie.octavo.isVerticalList
import kotlin.test.Test
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class RepositoryPullsScreenTest {
    private var listing by mutableStateOf(ItemListing(found = QueryResult(pulls(50))))
    private var isShown by mutableStateOf(true)

    /** PR を開いて戻ったときに、見ていた位置を保つ */
    @Test
    fun keepsPositionAfterComingBack() =
        runComposeUiTest {
            show()
            onNode(isVerticalList()).performScrollToIndex(40)
            onNodeWithText("PR 41").assertIsDisplayed()

            isShown = false
            waitForIdle()
            isShown = true
            waitForIdle()

            onNodeWithText("PR 41").assertIsDisplayed()
        }

    /** 絞る条件を変えたら、新しい一覧を先頭から見せる */
    @Test
    fun startsFromTopWithNewFilter() =
        runComposeUiTest {
            show()
            onNode(isVerticalList()).performScrollToIndex(40)

            listing = ItemListing(ItemFilter(ItemState.All))
            waitForIdle()
            listing = listing.copy(found = QueryResult(pulls(60)))
            waitForIdle()

            onNodeWithText("PR 1").assertIsDisplayed()
        }

    /** GitHub が返さない残りがあることを、一覧の最後で伝える */
    @Test
    fun tellsThatListIsCut() =
        runComposeUiTest {
            listing = listing.copy(found = listing.found.copy(total = 6877))
            show()

            onNode(isVerticalList()).performScrollToIndex(50)

            onNodeWithText("up to 1000 results", substring = true).assertIsDisplayed()
        }

    private fun ComposeUiTest.show() =
        setContent {
            val holder = rememberSaveableStateHolder()
            OctavoTheme(darkTheme = true) {
                if (isShown) {
                    holder.SaveableStateProvider("pulls") {
                        RepositoryPullsScreen(
                            RepositoryPullsUiState(listing),
                            onPerform = {},
                            onRefresh = {},
                            onOpen = {},
                            onCreate = {},
                            now = NOW,
                        )
                    }
                }
            }
        }

    private companion object {
        val NOW = Instant.parse("2026-01-10T00:00:00Z")
        val HANA = Actor("hana-k", avatarUrl = null, isPerson = true)

        fun pulls(count: Int) =
            PagedList(
                (1..count).map {
                    PullItem(
                        id = "$it",
                        ref = PullRequestRef("toga4", "octavo", it),
                        owner = HANA,
                        title = "PR $it",
                        state = PullState.Open,
                        author = HANA,
                        reviewers = emptyList(),
                        unresolvedThreads = PartialCount(0),
                        updatedAt = NOW,
                    )
                },
                nextPage = null,
            )
    }
}
