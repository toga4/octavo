package dev.clomie.octavo.feature.summaries

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.listing.Direction
import dev.clomie.octavo.core.listing.Order
import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.core.repository.repositorySummaryNode
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class SummariesViewModelTest : ViewModelTest() {
    private val asked = mutableListOf<String>()

    @Test
    fun searchesOwnedRepositories() =
        runTest {
            val viewModel = shown { OwnedRepositories("hana-k", it) }

            viewModel.filter { it.copy(kind = SummaryKind.Fork, language = NameChoice("Jupyter Notebook")) }
            advanceUntilIdle()
            viewModel.filter {
                it.copy(order = Order(SummaryOrder.Stars, Direction.Ascending), words = "wrap  user:tanuki")
            }
            advanceUntilIdle()

            assertEquals(
                listOf(
                    "user:hana-k fork:true sort:updated-desc",
                    "user:hana-k fork:only language:\"Jupyter Notebook\" sort:updated-desc",
                    "user:hana-k fork:only language:\"Jupyter Notebook\" wrap sort:stars-asc",
                ),
                asked.map { it.variable("query") },
            )
            assertEquals(
                listOf("hana-k/wrap"),
                viewModel.state.value.list
                    ?.items
                    ?.map { "${it.ref}" },
            )
        }

    /** 1 文字ごとに探さず、入力が止まってから探す */
    @Test
    fun waitsForTyping() =
        runTest {
            val viewModel = shown { OwnedRepositories("hana-k", it) }

            for (words in listOf("w", "wr", "wra")) {
                viewModel.filter { it.copy(words = words) }
                advanceTimeBy(100.milliseconds)
            }
            advanceUntilIdle()

            assertEquals(
                listOf("user:hana-k fork:true sort:updated-desc", "user:hana-k fork:true wra sort:updated-desc"),
                asked.map { it.variable("query") },
            )
        }

    /** GitHub が返すのは 1000 件までのため、残りがあることを伝える */
    @Test
    fun tellsCutSearch() =
        runTest {
            assertTrue(shown(total = 8_545) { OwnedRepositories("nagi", it) }.state.value.isCut)
            assertFalse(shown(total = 1_000) { OwnedRepositories("nagi", it) }.state.value.isCut)
        }

    /** 条件が無ければ、送るたびに続きを読む */
    @Test
    fun readsStarsByPage() =
        runTest {
            val viewModel = shown { StarredRepositories("hana-k", it) }
            assertEquals(listOf("nagi/web", "tanuki/dotfiles"), viewModel.names())

            viewModel.perform(SummariesAction.ReadMore)
            advanceUntilIdle()

            assertEquals(listOf("nagi/web", "tanuki/dotfiles", "tanuki/wrap"), viewModel.names())
            assertEquals(listOf("null", "2"), asked.map { it.variable("after") })
        }

    /** star を付けた順だけなら、古い順でもすべては読まず、GitHub に並べてもらう */
    @Test
    fun readsOldestStarsByPage() =
        runTest {
            val viewModel = shown { StarredRepositories("hana-k", it) }

            viewModel.filter { it.copy(order = Order(SummaryOrder.Starred, Direction.Ascending)) }
            advanceUntilIdle()

            assertEquals(listOf("DESC", "ASC"), asked.map { it.variable("direction") })
            assertEquals(listOf("nagi/web", "tanuki/dotfiles"), viewModel.names())
        }

    /** 端末の中で並べるときは、GitHub から新しい順に読んだものを、向きに合わせて並べ直す */
    @Test
    fun sortsStarsOnDevice() =
        runTest {
            val viewModel = shown { StarredRepositories("hana-k", it) }
            asked.clear()

            viewModel.filter { it.copy(order = Order(SummaryOrder.Stars, Direction.Ascending)) }
            advanceUntilIdle()
            assertEquals(listOf("tanuki/dotfiles", "nagi/web", "tanuki/wrap"), viewModel.names())
            viewModel.filter { it.copy(order = Order(SummaryOrder.Starred, Direction.Ascending), words = "tanuki") }
            advanceUntilIdle()
            assertEquals(listOf("tanuki/wrap", "tanuki/dotfiles"), viewModel.names())

            assertEquals(listOf("DESC", "DESC"), asked.map { it.variable("direction") })
        }

    /** GitHub は star の一覧を絞れないため、条件を付けたら、すべてを 1 回だけ読んで端末の中で絞る */
    @Test
    fun filtersStarsOnDevice() =
        runTest {
            val viewModel = shown { StarredRepositories("hana-k", it) }
            asked.clear()

            viewModel.filter { it.copy(order = Order(SummaryOrder.Stars)) }
            advanceUntilIdle()
            assertEquals(listOf("tanuki/wrap", "nagi/web", "tanuki/dotfiles"), viewModel.names())
            viewModel.filter { it.copy(kind = SummaryKind.Source, language = NameChoice("Kotlin")) }
            advanceUntilIdle()
            assertEquals(listOf("tanuki/wrap", "nagi/web"), viewModel.names())
            // 名前と説明の、どちらにある言葉でも探せる
            viewModel.filter { it.copy(words = "TANUKI 折り返す") }
            advanceUntilIdle()
            assertEquals(listOf("tanuki/wrap"), viewModel.names())
            assertEquals(2, asked.size)

            viewModel.refresh(byUser = true)
            advanceUntilIdle()
            assertEquals(4, asked.size)
        }

    @Test
    fun findsLanguages() =
        runTest {
            val viewModel = shown { StarredRepositories("hana-k", it) }

            viewModel.perform(SummariesAction.FindLanguages(""))
            advanceUntilIdle()

            val languages = viewModel.state.value.languages.items
            assertEquals(listOf("Kotlin", "Shell"), languages.map { it.name })
        }

    private fun SummariesViewModel.names() =
        state.value.list
            ?.items
            ?.map { "${it.ref}" }

    private fun SummariesViewModel.filter(change: (SummaryFilter) -> SummaryFilter) =
        perform(SummariesAction.Filter(change(state.value.filter)))

    private suspend fun TestScope.shown(
        total: Int = 1,
        source: (GitHubClient) -> SummarySource,
    ): SummariesViewModel {
        val gitHub =
            fakeGitHub { body ->
                asked += body
                when {
                    "type: REPOSITORY" in body -> searchResponse(total)
                    body.variable("after") == "2" -> stars(repositorySummaryNode("tanuki/wrap", stars = 90))
                    else -> stars(WEB, DOTFILES, next = "2")
                }
            }
        val viewModel = SummariesViewModel(source(gitHub))
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private fun String.variable(name: String) =
        Json
            .parseToJsonElement(this)
            .jsonObject
            .getValue("variables")
            .jsonObject
            .getValue(name)
            .jsonPrimitive.content

    private fun searchResponse(total: Int): String {
        val found = nodes(repositorySummaryNode("hana-k/wrap")).drop(1)
        return """{"data": {"search": {"total": $total, $found}}"""
    }

    private fun stars(
        vararg repositories: String,
        next: String? = null,
    ) = """{"data": {"user": {"starredRepositories": ${nodes(*repositories, next = next)}}}}"""

    private companion object {
        val WEB = repositorySummaryNode("nagi/web", stars = 12, description = "Nagi の画面")
        val DOTFILES = repositorySummaryNode("tanuki/dotfiles", stars = 3, language = "Shell", isFork = true)
    }
}
