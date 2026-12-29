package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.listing.OwnerApi
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.listing.RepositoryScope
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.found
import dev.clomie.octavo.sentIds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class PullsViewModelTest : ViewModelTest() {
    private var lists = """{"data": {"search": ${found(ITEM)}}}"""

    /** 状態を問い合わせた PR の ID */
    private val requested = mutableListOf<String>()
    private var statuses = CompletableDeferred("""{"data": {"nodes": [$STATUS]}}""")
    private var owner = """{"data": {"repositoryOwner": {"__typename": "Organization", "login": "nagi"}}}"""

    @Test
    fun showsListsBeforeStatuses() =
        runTest {
            val response = statuses.await()
            statuses = CompletableDeferred()
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)

            val listed = viewModel.state.first { it.lists != null }
            assertEquals(emptyMap(), listed.statuses)

            viewModel.show(listOf("a"))
            statuses.complete(response)
            val loaded = viewModel.state.first { it.statuses.isNotEmpty() }
            assertEquals(setOf("a"), loaded.statuses.keys)
        }

    /** 状態は GitHub が計算に時間をかけるため、画面に見えていない PR の分は読まない */
    @Test
    fun readsStatusesOfVisibleRowsOnly() =
        runTest {
            lists = """{"data": {"search": ${found(ITEM, ITEM.replace("\"a\"", "\"b\""))}}}"""
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            assertEquals(emptyList(), requested)

            viewModel.show(listOf("b"))
            advanceUntilIdle()
            assertEquals(listOf("b"), requested)

            // 読み直すと、見えている行の状態も新しくする
            viewModel.refresh(byUser = true)
            advanceUntilIdle()
            assertEquals(listOf("b", "b"), requested)
        }

    /** 画面に出る前に、初めに見えるはずの行の状態まで読んでおく。画面に戻るたびに頼んでも、読み直さない */
    @Test
    fun preloadsFirstRows() =
        runTest {
            val ids = ('a'..'z').map { "$it" }
            val items = ids.map { ITEM.replace("\"a\"", "\"$it\"") }
            lists = """{"data": {"search": ${found(*items.toTypedArray())}}}"""
            val viewModel = viewModel()

            repeat(2) {
                viewModel.preload()
                advanceUntilIdle()
            }

            assertEquals(
                26,
                viewModel.state.value.lists
                    ?.mine
                    ?.size,
            )
            assertEquals(ids.take(10), requested)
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

    @Test
    fun changesFilter() =
        runTest {
            val viewModel = viewModel()
            val nagi = RepositoryScope("nagi")

            viewModel.changeFilter { it.toggle(nagi, repos = emptyList()) }

            val filtered = viewModel.state.first { it.filter.scopes.isNotEmpty() }
            assertEquals(listOf(nagi), filtered.filter.scopes)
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

    /** アイコンを読めなくても、一覧は最後まで読む */
    @Test
    fun showsStatusesWhenOwnerIsUnreadable() =
        runTest {
            owner = """{"errors": [{"message": "rate limited"}]}"""
            val viewModel = viewModel(RepositoryFilter(listOf(RepositoryScope("nagi"))))
            viewModel.show(listOf("a"))
            viewModel.refresh(byUser = false)

            val state = viewModel.state.first { !it.progress.isLoading && it.statuses.isNotEmpty() }

            assertEquals(null, state.error)
            assertEquals(emptyList(), state.filter.owners)
        }

    private suspend fun viewModel(filter: RepositoryFilter = RepositoryFilter()): PullsViewModel {
        val gitHub =
            fakeGitHub { body ->
                when {
                    "search(" in body -> lists
                    "repositoryOwner(" in body -> owner
                    else -> statuses.await().also { requested += body.sentIds() }
                }
            }
        return PullsViewModel(
            PullsApi(gitHub),
            savedFile(serializer<Notes>(), Notes()),
            savedFile(serializer<RepositoryFilter>(), filter),
            OwnerApi(gitHub),
        )
    }

    private companion object {
        const val ITEM = """{
          "id": "a", "number": 42, "title": "差分を読みやすくする", "state": "OPEN", "isDraft": true,
          "updatedAt": "2026-01-02T03:04:05Z",
          "repository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"}},
          "reviewThreads": {"pageInfo": {"hasNextPage": false}, "nodes": []}
        }"""
        const val STATUS = """{
          "id": "a", "additions": 1, "deletions": 0, "commits": {"nodes": []}
        }"""
    }
}
