package dev.clomie.octavo.feature.discussions

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.discussion.DiscussionStatus
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.ItemFilter
import dev.clomie.octavo.core.listing.ItemState
import dev.clomie.octavo.core.listing.ListingAction
import dev.clomie.octavo.core.query.RemoteValues
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.itemFilterApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RepositoryDiscussionsViewModelTest : ViewModelTest() {
    private val queries = mutableListOf<String>()

    @Test
    fun readsItems() =
        runTest {
            val item =
                loaded()
                    .state.value.listing.found.list
                    ?.items
                    ?.single()

            assertEquals(DiscussionRef("toga4", "octavo", 7), item?.ref)
            assertEquals(QUESTIONS, item?.category)
            assertEquals(DiscussionStatus(closedAs = null, isAnswered = true, isAnswerable = true), item?.status)
            assertEquals(4 to 2, item?.let { it.upvotes to it.comments })
            assertContains(queries.single(), "type: DISCUSSION")
            assertContains(queries.single(), "repo:toga4/octavo is:open sort:updated-desc")
        }

    @Test
    fun filtersByCategory() =
        runTest {
            val viewModel = loaded()
            viewModel.perform(ListingAction.FindCategories("q"))
            advanceUntilIdle()
            val category =
                viewModel.state.value.listing.categories.items
                    .single()
            assertEquals(QUESTIONS, category)

            viewModel.perform(ListingAction.Filter(ItemFilter(ItemState.Unanswered, category = category)))
            advanceUntilIdle()

            assertContains(queries.last(), """is:open is:unanswered category:\"Q&A\"""")
        }

    /** 言葉の欄に `category:` を書いたときの候補 */
    @Test
    fun suggestsCategories() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(ListingAction.FindValues(RemoteValues.Categories, ""))
            advanceUntilIdle()

            assertEquals(
                listOf("Q&A", "Ideas"),
                viewModel.state.value.listing.values[RemoteValues.Categories]
                    ?.map { it.text },
            )
        }

    private suspend fun TestScope.loaded(): RepositoryDiscussionsViewModel {
        val gitHub =
            fakeGitHub { body ->
                if ("search(" in body) {
                    queries += body
                    discussionsResponse()
                } else {
                    categoriesResponse()
                }
            }
        val viewModel =
            RepositoryDiscussionsViewModel(
                RepositoryRef("toga4", "octavo"),
                DiscussionsApi(gitHub),
                itemFilterApi(gitHub),
            )
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private companion object {
        val QUESTIONS = DiscussionCategory("qa", "Q&A", "🙏", isAnswerable = true)
    }
}
