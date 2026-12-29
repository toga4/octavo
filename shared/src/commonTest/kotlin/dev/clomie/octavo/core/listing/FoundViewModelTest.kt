package dev.clomie.octavo.core.listing

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.FoundPage
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PageInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class FoundViewModelTest : ViewModelTest() {
    private val asked = mutableListOf<String>()
    private val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
    private var failure: GitHubException? = null

    // ViewModel は、作ったときのメインスレッドを使い続ける。テストが用意した後に作る
    private val viewModel by lazy { FoundViewModel(Source()) }

    /** 画面に戻るたびに同じ言葉を渡しても、探し直さない */
    @Test
    fun searchesOnceForSameWords() =
        runTest {
            repeat(2) {
                viewModel.search("a")
                advanceUntilIdle()
            }
            assertEquals(
                listOf("a 1", "a 2"),
                viewModel.state.value.found.list
                    ?.items,
            )

            viewModel.perform(FoundAction.ReadMore)
            advanceUntilIdle()

            assertEquals(
                listOf("a 1", "a 2", "a 3"),
                viewModel.state.value.found.list
                    ?.items,
            )
            assertEquals(listOf("a", "a after 2"), asked)
        }

    /** 言葉を変えた後に、前の言葉の結果が届いても、見せない */
    @Test
    fun ignoresResultOfFormerWords() =
        runTest {
            gates["a"] = CompletableDeferred()
            viewModel.search("a")
            testScheduler.runCurrent()
            viewModel.search("b")
            gates.getValue("a").complete(Unit)
            advanceUntilIdle()

            assertEquals(
                listOf("b 1", "b 2"),
                viewModel.state.value.found.list
                    ?.items,
            )
            assertEquals("b".length, viewModel.state.value.found.total)
        }

    /** 失敗した後は、同じ言葉でもう一度探せる */
    @Test
    fun retriesAfterFailure() =
        runTest {
            failure = GitHubException.TooManyRequests()
            viewModel.search("a")
            advanceUntilIdle()
            assertEquals(failure?.message, viewModel.state.value.progress.error)

            failure = null
            viewModel.perform(FoundAction.Refresh)
            advanceUntilIdle()

            assertEquals(null, viewModel.state.value.progress.error)
            assertEquals(
                listOf("a 1", "a 2"),
                viewModel.state.value.found.list
                    ?.items,
            )
        }

    /** 見えた行の項目を、後から読む */
    @Test
    fun readsDetailsOfVisibleRows() =
        runTest {
            viewModel.search("a")
            advanceUntilIdle()
            viewModel.perform(FoundAction.Show(listOf("a 1")))
            advanceUntilIdle()

            assertEquals(mapOf("a 1" to 3), viewModel.state.value.details)
        }

    private inner class Source : FoundSource<String, Int> {
        override suspend fun find(
            query: String,
            after: String?,
        ): FoundPage<String> {
            asked += query + after?.let { " after $it" }.orEmpty()
            gates[query]?.await()
            failure?.let { throw it }
            val nodes =
                if (after == null) {
                    Nodes(listOf("$query 1", "$query 2"), PageInfo(hasNextPage = true, endCursor = "2"))
                } else {
                    Nodes(listOf("$query 3"), PageInfo(hasNextPage = false, endCursor = null))
                }
            return FoundPage(nodes, total = query.length, error = null)
        }

        override fun idOf(item: String) = item

        override suspend fun details(
            ids: List<String>,
            known: Set<String>,
            onRead: (Map<String, Int>) -> Unit,
        ) = onRead(ids.associateWith { it.length })
    }
}
