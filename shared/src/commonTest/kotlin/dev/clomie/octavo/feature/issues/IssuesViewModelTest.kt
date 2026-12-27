package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.listing.OwnerApi
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.listing.RepositoryScope
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals

class IssuesViewModelTest : ViewModelTest() {
    private var lists = issuesResponse()
    private val statuses = CompletableDeferred<String>()
    private val owner = """{"data": {"repositoryOwner": {"__typename": "Organization", "login": "nagi"}}}"""

    @Test
    fun showsListsBeforeStatuses() =
        runTest {
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)

            val listed = viewModel.state.first { it.lists != null }
            assertEquals(1, listed.lists?.assigned?.size)
            assertEquals(emptyMap(), listed.statuses)

            val _ = statuses.complete(issueStatusesResponse())
            val loaded = viewModel.state.first { !it.progress.isLoading }
            assertEquals("In review", loaded.statuses["a"]?.name)
        }

    @Test
    fun keepsListsWhenReloadingFails() =
        runTest {
            val _ = statuses.complete(issueStatusesResponse())
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val loaded = viewModel.state.first { it.lists != null && it.progress == Progress() }

            lists = """{"errors": [{"message": "rate limited"}]}"""
            viewModel.refresh(byUser = false)
            val failed = viewModel.state.first { it.error != null }

            assertEquals("rate limited", failed.error)
            assertEquals(loaded.lists, failed.lists)
        }

    @Test
    fun changesFilter() =
        runTest {
            val viewModel = viewModel()
            val nagi = RepositoryScope("nagi")

            viewModel.changeFilter { it.toggle(nagi, repos = emptyList()) }

            assertEquals(
                listOf(nagi),
                viewModel.state
                    .first { it.filter.scopes.isNotEmpty() }
                    .filter.scopes,
            )
        }

    /** 一覧に 1 件も無い持ち主は、アイコンを見せるために GitHub から読む */
    @Test
    fun readsOwnerWithoutItems() =
        runTest {
            val viewModel = viewModel(RepositoryFilter(listOf(RepositoryScope("nagi"), RepositoryScope("toga4"))))
            viewModel.refresh(byUser = false)

            val state = viewModel.state.first { it.filter.owners.size == 2 }

            assertEquals(listOf("nagi" to false, "toga4" to true), state.filter.owners.map { it.name to it.isPerson })
        }

    private suspend fun viewModel(filter: RepositoryFilter = RepositoryFilter()): IssuesViewModel {
        val gitHub =
            fakeGitHub { body ->
                when {
                    "search(" in body -> lists
                    "repositoryOwner(" in body -> owner
                    else -> statuses.await()
                }
            }
        return IssuesViewModel(
            IssuesApi(gitHub),
            savedFile(serializer<RepositoryFilter>(), filter),
            OwnerApi(gitHub),
        )
    }
}
