package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.listing.ItemFilter
import dev.clomie.octavo.core.listing.ItemFilterApi
import dev.clomie.octavo.core.listing.ItemState
import dev.clomie.octavo.core.listing.ListingAction
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.queryApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RepositoryIssuesViewModelTest : ViewModelTest() {
    private val queries = mutableListOf<String>()
    private var state = "OPEN"

    @Test
    fun readsStatusesOfVisibleRows() =
        runTest {
            val viewModel = loadedViewModel()
            assertEquals(emptyMap(), viewModel.state.value.statuses)

            viewModel.perform(ListingAction.Show(listOf("a")))
            advanceUntilIdle()

            assertEquals(
                "In review",
                viewModel.state.value.statuses["a"]
                    ?.name,
            )
        }

    /** 細かい状態を読むまでも、閉じた Issue を、開いている Issue として見せない */
    @Test
    fun showsClosedIssues() =
        runTest {
            val viewModel = loadedViewModel()
            state = "CLOSED"

            viewModel.perform(ListingAction.Filter(ItemFilter(ItemState.Closed)))
            advanceUntilIdle()

            assertContains(queries.last(), "repo:toga4/octavo is:issue is:closed")
            val item =
                viewModel.state.value.listing.list
                    ?.items
                    ?.single()
            assertEquals(IssueStatus.Stage.Completed, item?.status?.stage)
            assertEquals("hana-k", item?.author?.name)
            assertEquals(listOf("不具合"), item?.labels?.map { it.name })
        }

    /** ラベルから開いたときは、読み終える前から、そのラベルで絞っていることを見せる */
    @Test
    fun startsWithLabel() =
        runTest {
            val filter = ItemFilter(labels = listOf(Label("l1", "good first issue", color = null)))
            val viewModel = viewModel(filter)
            assertEquals(filter, viewModel.state.value.listing.filter)

            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            assertContains(queries.single(), """is:issue is:open label:\"good first issue\"""")
            assertEquals(filter, viewModel.state.value.listing.filter)
        }

    private suspend fun TestScope.loadedViewModel(): RepositoryIssuesViewModel {
        val viewModel = viewModel()
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private suspend fun viewModel(filter: ItemFilter = ItemFilter()): RepositoryIssuesViewModel {
        val gitHub =
            fakeGitHub { body ->
                if ("search(" in body) {
                    queries += body
                    issuesResponse(state = state)
                } else {
                    issueStatusesResponse()
                }
            }
        return RepositoryIssuesViewModel(
            OCTAVO,
            IssuesApi(gitHub),
            ItemFilterApi(gitHub, LabelApi(gitHub), queryApi(gitHub)),
            filter,
        )
    }
}
