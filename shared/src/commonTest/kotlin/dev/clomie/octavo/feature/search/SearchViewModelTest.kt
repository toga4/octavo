package dev.clomie.octavo.feature.search

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.attribute.MilestoneApi
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.listing.ItemKind
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.query.QueryApi
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest : ViewModelTest() {
    private val repository = RepositoryRef("toga4", "octavo")
    private val recent = savedFile(serializer<RecentSearches>(), RecentSearches())

    /** リポジトリから開くと、その中だけを探す。GitHub の全体に広げると、探せる種類が増える */
    @Test
    fun widensToGitHub() =
        runTest {
            val viewModel = viewModel(repository, words = "")
            assertEquals(null, viewModel.state.value.request)

            viewModel.perform(SearchAction.Search(" 検索 OR 一覧 "))
            val inRepository = viewModel.state.value
            assertEquals("repo:toga4/octavo is:pr (検索 OR 一覧)", inRepository.request?.toQuery(ItemKind.Pull))
            assertEquals(
                listOf(SearchKind.Pulls, SearchKind.Issues, SearchKind.Code, SearchKind.Commits),
                inRepository.kinds,
            )

            viewModel.perform(SearchAction.SetScope(isInRepository = false))
            val everywhere = viewModel.state.value
            assertEquals("is:issue (検索 OR 一覧)", everywhere.request?.toQuery(ItemKind.Issue))
            assertEquals(SearchKind.entries.toList(), everywhere.kinds)
        }

    /** 値の無い条件は、書いていないものとして扱う */
    @Test
    fun ignoresUnfinishedCondition() =
        runTest {
            val viewModel = viewModel(repository, words = "")

            viewModel.perform(SearchAction.Search("author:"))
            assertEquals(null, viewModel.state.value.request)

            viewModel.perform(SearchAction.Search("行番号 author:"))
            assertEquals(
                "行番号",
                viewModel.state.value.request
                    ?.words,
            )
            advanceUntilIdle()
            assertEquals(listOf("行番号"), viewModel.state.value.recent)
        }

    /** 探した言葉を新しい順に残す。同じ言葉は 1 つにまとめ、空の言葉は残さない */
    @Test
    fun remembersWords() =
        runTest {
            val viewModel = viewModel(repository = null, words = "a")
            advanceUntilIdle()
            for (words in listOf("b", "a", "  ")) {
                viewModel.perform(SearchAction.Search(words))
                advanceUntilIdle()
            }
            assertEquals(listOf("a", "b"), viewModel.state.value.recent)
            assertEquals(null, viewModel.state.value.request)

            viewModel.perform(SearchAction.Forget("a"))
            advanceUntilIdle()
            assertEquals(listOf("b"), viewModel.state.value.recent)
        }

    /** 古いものから捨て、一覧が伸び続けないようにする */
    @Test
    fun forgetsOldWords() {
        val words = (1..30).fold(RecentSearches()) { recent, number -> recent.add("$number") }.words

        assertEquals("30", words.first())
        assertEquals(20, words.size)
    }

    private suspend fun viewModel(
        repository: RepositoryRef?,
        words: String,
    ): SearchViewModel {
        val gitHub = fakeGitHub { error("候補を読んでいない") }
        val api = QueryApi(gitHub, LabelApi(gitHub), MilestoneApi(gitHub), PeopleApi(gitHub))
        return SearchViewModel(repository, words, recent, api)
    }
}
