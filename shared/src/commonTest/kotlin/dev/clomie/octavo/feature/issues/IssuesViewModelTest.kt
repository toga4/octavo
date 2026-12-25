package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.listing.RepositoryScope
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals

class IssuesViewModelTest : ViewModelTest() {
    private var lists = issuesResponse()
    private val statuses = CompletableDeferred<String>()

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

    private suspend fun viewModel() =
        IssuesViewModel(
            IssuesApi(fakeGitHub { body -> if ("search(" in body) lists else statuses.await() }),
            JsonFile(
                FakeFileSystem(),
                "/data".toPath(),
                "issue-filter.json",
                serializer<RepositoryFilter>(),
                RepositoryFilter(),
            ),
        )
}
