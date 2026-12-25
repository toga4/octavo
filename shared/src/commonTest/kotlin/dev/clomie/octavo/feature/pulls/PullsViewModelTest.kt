package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals

class PullsViewModelTest : ViewModelTest() {
    private var lists = """{"data": {"search": ${nodes(ITEM)}}}"""
    private var statuses = CompletableDeferred("""{"data": {"nodes": [$STATUS]}}""")

    @Test
    fun showsListsBeforeStatuses() =
        runTest {
            val response = statuses.await()
            statuses = CompletableDeferred()
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)

            val listed = viewModel.state.first { it.lists != null }
            assertEquals(emptyMap(), listed.statuses)

            statuses.complete(response)
            val loaded = viewModel.state.first { !it.progress.isLoading }
            assertEquals(setOf("a"), loaded.statuses.keys)
        }

    @Test
    fun keepsListsWhenReloadingFails() =
        runTest {
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val loaded = viewModel.state.first { !it.progress.isLoading }

            lists = """{"errors": [{"message": "rate limited"}]}"""
            viewModel.refresh(byUser = false)
            val failed = viewModel.state.first { it.error != null }

            assertEquals("rate limited", failed.error)
            assertEquals(loaded.lists, failed.lists)
        }

    @Test
    fun reportsUnreadablePullsWithReadableOnes() =
        runTest {
            lists = lists.dropLast(1) + """, "errors": [{"message": "restricted"}]}"""
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)

            val state = viewModel.state.first { !it.progress.isLoading }

            assertEquals(Progress(), state.progress)
            assertEquals("restricted", state.error)
            assertEquals(1, state.lists?.mine?.size)
        }

    /** 絞っても、読んだ一覧は残し、外せばすぐに見せる */
    @Test
    fun filtersShownLists() =
        runTest {
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val _ = viewModel.state.first { it.lists != null && it.progress == Progress() }
            val other = PullScope("nagi")

            viewModel.changeFilter { it.toggle(other, repos = emptyList()) }
            val filtered = viewModel.state.first { it.filter.scopes.isNotEmpty() }
            assertEquals(0, filtered.shownLists?.mine?.size)
            assertEquals(1, filtered.lists?.mine?.size)

            viewModel.changeFilter { it.remove(other) }
            val all = viewModel.state.first { it.filter.scopes.isEmpty() }
            assertEquals(1, all.shownLists?.mine?.size)
        }

    private suspend fun viewModel() =
        PullsViewModel(
            PullsApi(fakeGitHub { body -> if ("search(" in body) lists else statuses.await() }),
            JsonFile(FakeFileSystem(), "/data".toPath(), "notes.json", serializer<Notes>(), Notes()),
            JsonFile(FakeFileSystem(), "/data".toPath(), "pull-filter.json", serializer<PullFilter>(), PullFilter()),
        )

    private companion object {
        const val ITEM = """{
          "id": "a", "number": 42, "title": "差分を読みやすくする", "isDraft": true,
          "updatedAt": "2026-01-02T03:04:05Z",
          "repository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"}},
          "reviewThreads": {"pageInfo": {"hasNextPage": false}, "nodes": []}
        }"""
        const val STATUS = """{
          "id": "a", "additions": 1, "deletions": 0, "commits": {"nodes": []}
        }"""
    }
}
