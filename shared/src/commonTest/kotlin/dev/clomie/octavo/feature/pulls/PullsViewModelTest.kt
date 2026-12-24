package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.task.Progress
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class PullsViewModelTest {
    private var lists = """{"data": {"search": {"pageInfo": {"hasNextPage": false}, "nodes": [$ITEM]}}}"""
    private var statuses = CompletableDeferred("""{"data": {"nodes": [$STATUS]}}""")

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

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

    private suspend fun viewModel(): PullsViewModel {
        val session = Session(FakeTokenStore("token-1")).apply { restore() }
        val engine =
            MockEngine { request ->
                val isSearch = "search(" in request.body.toByteArray().decodeToString()
                respond(if (isSearch) lists else statuses.await())
            }
        return PullsViewModel(PullsApi(GitHubClient(engine, session)))
    }

    private companion object {
        const val ITEM = """{
          "id": "a", "number": 42, "title": "差分を読みやすくする", "isDraft": true,
          "updatedAt": "2026-01-02T03:04:05Z",
          "repository": {"name": "octavo", "owner": {"login": "toga4"}},
          "reviewThreads": {"pageInfo": {"hasNextPage": false}, "nodes": []}
        }"""
        const val STATUS = """{
          "id": "a", "additions": 1, "deletions": 0, "mergeStateStatus": "CLEAN", "commits": {"nodes": []}
        }"""
    }
}
