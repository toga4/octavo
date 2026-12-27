package dev.clomie.octavo.feature.history

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.code.RefApi
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest : ViewModelTest() {
    private val bodies = mutableListOf<String>()
    private val place = CodePlace(RepositoryRef("toga4", "octavo"), path = "src")

    /** 続けて読むと、次のページを足す。既定のブランチの名前は、読んでから分かる */
    @Test
    fun readsPages() =
        runTest {
            val viewModel = shown()
            assertEquals(place.copy(revision = "main"), viewModel.state.value.place)
            assertEquals(listOf("a1", "b2"), viewModel.shas)

            viewModel.perform(HistoryAction.ReadMore)
            advanceUntilIdle()

            assertEquals(listOf("a1", "b2", "c3"), viewModel.shas)
            assertNull(
                viewModel.state.value.list
                    ?.nextPage,
            )
        }

    /** 別の版を選ぶと、同じ場所の履歴を読み直す。前の版の続きは混ぜない */
    @Test
    fun selectsRef() =
        runTest {
            val viewModel = shown()
            viewModel.perform(HistoryAction.ReadMore)

            viewModel.perform(HistoryAction.SelectRef(RefChoice("v1", isTag = true)))
            assertNull(viewModel.state.value.list)
            advanceUntilIdle()

            assertEquals(place.copy(revision = "v1"), viewModel.state.value.place)
            assertEquals(true, viewModel.state.value.isTag)
            assertEquals(false, viewModel.state.value.isDefault)
            assertEquals(listOf("d4"), viewModel.shas)
        }

    /** CI の結果は、画面に見えた行の分だけを後から読む。見出しと、続きを読む行の key は無視する */
    @Test
    fun readsChecksOfVisibleRows() =
        runTest {
            val viewModel = shown()
            assertEquals(emptyMap(), viewModel.state.value.checks)

            viewModel.perform(HistoryAction.Show(listOf("day:id-a1", "id-a1", "more")))
            advanceUntilIdle()

            assertEquals(
                1,
                viewModel.state.value.checks
                    .getValue("id-a1")
                    .passed,
            )
            assertContains(bodies.last(), """"ids":["id-a1"]""")
        }

    /** 日の境は、端末の時間帯で決める */
    @Test
    fun dividesByDay() {
        val items =
            listOf("2026-12-24T15:30:00Z", "2026-12-24T14:59:00Z", "2026-12-23T15:00:00Z", "2026-12-23T14:00:00Z")
                .map { HistoryItem(it, Commit("a1", "変更", Actor.Ghost, Instant.parse(it), 1, 1)) }

        val days = items.byDay(UtcOffset(hours = 9).asTimeZone())

        assertEquals(listOf("2026-12-25", "2026-12-24", "2026-12-23"), days.map { "${it.date}" })
        assertEquals(listOf(1, 2, 1), days.map { it.items.size })
    }

    private val HistoryViewModel.shas get() =
        state.value.list
            ?.items
            ?.map { it.commit.sha }

    private suspend fun TestScope.shown(): HistoryViewModel {
        val gitHub =
            fakeGitHub { body ->
                bodies += body
                when {
                    "nodes(ids" in body -> historyChecksResponse("a1" to nodes(PASSED))
                    "v1^{commit}" in body -> historyResponse(historyNode("d4"), isTag = true)
                    """"after":"next"""" in body -> historyResponse(historyNode("c3"))
                    else -> historyResponse(historyNode("a1"), historyNode("b2"), next = "next")
                }
            }
        val viewModel = HistoryViewModel(place, HistoryApi(gitHub), RefApi(gitHub))
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private companion object {
        const val PASSED = """{"__typename": "StatusContext", "context": "lint", "state": "SUCCESS"}"""
    }
}
