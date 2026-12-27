package dev.clomie.octavo.feature.pulls

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.listing.ItemFilter
import dev.clomie.octavo.core.listing.ItemFilterApi
import dev.clomie.octavo.core.listing.ItemOrder
import dev.clomie.octavo.core.listing.ItemState
import dev.clomie.octavo.core.listing.ListingAction
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.query.QueryScope
import dev.clomie.octavo.core.query.QueryTarget
import dev.clomie.octavo.core.query.RemoteValues
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.found
import dev.clomie.octavo.nodes
import dev.clomie.octavo.queryApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class RepositoryPullsViewModelTest : ViewModelTest() {
    /** 次に読むページを、完了するまで待たせる */
    private var gate: CompletableDeferred<Unit>? = null

    /** 送った検索の文 */
    private val queries = mutableListOf<String>()

    /** 詳細を読んだ PR */
    private val read = mutableListOf<String>()

    @Test
    fun readsPageByPage() =
        runTest {
            val viewModel = loadedViewModel()
            assertEquals(listOf(1), viewModel.numbers)
            assertEquals(1, viewModel.state.value.listing.total)

            viewModel.perform(ListingAction.ReadMore)
            advanceUntilIdle()

            assertEquals(listOf(1, 2), viewModel.numbers)
            assertNull(
                viewModel.state.value.listing.list
                    ?.nextPage,
            )
        }

    @Test
    fun showsEveryState() =
        runTest {
            val viewModel = loadedViewModel()
            viewModel.perform(ListingAction.ReadMore)
            advanceUntilIdle()

            assertEquals(
                listOf(PullState.Draft, PullState.Merged),
                viewModel.state.value.listing.list
                    ?.items
                    ?.map { it.state },
            )
        }

    /** 差分の行数と CI は、画面に見えた PR の分だけを読む */
    @Test
    fun readsStatusesOfVisibleRows() =
        runTest {
            val viewModel = loadedViewModel()
            assertEquals(emptyList(), read)

            repeat(2) { viewModel.perform(ListingAction.Show(listOf("id-1"))) }
            advanceUntilIdle()

            assertEquals(listOf("id-1"), read)
            assertEquals(setOf("id-1"), viewModel.state.value.statuses.keys)
            // 引っ張って読み直したら、見えている行も読み直す
            viewModel.refresh(byUser = true)
            advanceUntilIdle()
            assertEquals(listOf("id-1", "id-1"), read)
        }

    /** 絞る条件を変えると、続きの位置も捨てて、先頭から読む */
    @Test
    fun startsOverWhenFilterChanges() =
        runTest {
            val viewModel = loadedViewModel()
            viewModel.perform(ListingAction.ReadMore)
            advanceUntilIdle()

            viewModel.perform(ListingAction.Filter(ItemFilter(ItemState.Merged, order = ItemOrder.Newest)))
            assertNull(viewModel.state.value.listing.list)
            advanceUntilIdle()

            assertContains(queries.last(), "repo:toga4/octavo is:pr is:merged sort:created-desc")
            assertContains(queries.last(), """"after":null""")
            assertEquals(listOf(1), viewModel.numbers)
        }

    /** 条件を変える前に始めた読み込みが後から終わっても、新しい一覧に混ぜない */
    @Test
    fun ignoresPageOfPreviousFilter() =
        runTest {
            val viewModel = loadedViewModel()
            val slow = CompletableDeferred<Unit>().also { gate = it }
            viewModel.perform(ListingAction.ReadMore)
            advanceUntilIdle()
            gate = null

            viewModel.perform(ListingAction.Filter(ItemFilter(ItemState.Merged)))
            advanceUntilIdle()
            slow.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf(1), viewModel.numbers)
            assertEquals(1, viewModel.state.value.listing.total)
        }

    /** 言葉は、入力が止まってから 1 回だけ探す。待っている間は、前の一覧を残す */
    @Test
    fun searchesAfterTyping() =
        runTest {
            val viewModel = loadedViewModel()
            val before = queries.size

            listOf("行", "行番", "行番号").forEach {
                viewModel.perform(ListingAction.Filter(ItemFilter(words = it)))
                advanceTimeBy(100)
            }
            assertEquals(before, queries.size)
            assertEquals(listOf(1), viewModel.numbers)
            advanceUntilIdle()

            assertEquals(before + 1, queries.size)
            assertContains(queries.last(), "is:open (行番号) sort:")

            // 値を書くまでは、条件が無いのと同じである
            viewModel.perform(ListingAction.Filter(ItemFilter(words = "行番号 author:")))
            advanceUntilIdle()
            assertEquals(before + 1, queries.size)
            assertEquals("行番号 author:", viewModel.state.value.listing.filter.words)
        }

    /** 言葉の欄に `label:` と書くと、このリポジトリのラベルを候補にする */
    @Test
    fun findsValuesOfCondition() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(ListingAction.FindValues(RemoteValues.Labels, "不"))
            advanceUntilIdle()

            val listing = viewModel.state.value.listing
            assertEquals(QueryScope(QueryTarget.Pulls, RepositoryRef("toga4", "octavo")), listing.scope)
            assertEquals(listOf("不具合", "要望"), listing.values[RemoteValues.Labels]?.map { it.text })
        }

    /** GitHub の検索は bot を返さないため、一覧にある作者も候補にする */
    @Test
    fun findsBotsInList() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(ListingAction.FindPeople("rev"))
            advanceUntilIdle()

            assertEquals(
                listOf("reviko", "review-bot"),
                viewModel.state.value.listing.people.items
                    .map { it.key },
            )
        }

    @Test
    fun findsLabels() =
        runTest {
            val viewModel = loadedViewModel()

            viewModel.perform(ListingAction.FindLabels("不"))
            advanceUntilIdle()

            assertEquals(
                listOf("不具合"),
                viewModel.state.value.listing.labels.items
                    .map { it.name },
            )
        }

    private val RepositoryPullsViewModel.numbers
        get() =
            state.value.listing.list
                ?.items
                ?.map { it.ref.number }

    /** ラベルから開いたときは、読み終える前から、そのラベルで絞っていることを見せる */
    @Test
    fun startsWithLabel() =
        runTest {
            val filter = ItemFilter(labels = listOf(Label("l1", "good first issue", color = null)))
            val viewModel = viewModel(filter)
            assertEquals(filter, viewModel.state.value.listing.filter)

            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            assertContains(queries.first(), """is:pr is:open label:\"good first issue\"""")
            assertEquals(filter, viewModel.state.value.listing.filter)
        }

    private suspend fun TestScope.loadedViewModel(): RepositoryPullsViewModel {
        val viewModel = viewModel()
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private suspend fun viewModel(filter: ItemFilter = ItemFilter()): RepositoryPullsViewModel {
        val gitHub =
            fakeGitHub { body ->
                when {
                    "search(" in body -> {
                        queries += body
                        val page =
                            if ("cursor-1" in body) {
                                gate?.await()
                                found(item(2, "MERGED"), total = 2)
                            } else {
                                found(item(1, "OPEN"), next = "cursor-1")
                            }
                        """{"data": {"search": $page}}"""
                    }

                    "additions" in body -> {
                        val ids = Regex("id-\\d").findAll(body).map { it.value }.toList()
                        read += ids
                        val statuses =
                            ids.map { """{"id": "$it", "additions": 1, "deletions": 0, "commits": {"nodes": []}}""" }
                        """{"data": {"nodes": [${statuses.joinToString()}]}}"""
                    }

                    "mentionableUsers" in body -> {
                        val people = nodes("""{"__typename": "User", "login": "reviko"}""")
                        """{"data": {"repository": {"mentionableUsers": $people}}}"""
                    }

                    else -> {
                        val labels =
                            listOf("不具合", "要望").map { """{"id": "$it", "name": "$it", "color": "d73a4a"}""" }
                        """{"data": {"repository": {"labels": ${nodes(*labels.toTypedArray())}}}}"""
                    }
                }
            }
        return RepositoryPullsViewModel(
            RepositoryRef("toga4", "octavo"),
            PullsApi(gitHub),
            ItemFilterApi(gitHub, LabelApi(gitHub), queryApi(gitHub)),
            savedFile(serializer<Notes>(), Notes()),
            filter,
        )
    }

    private fun item(
        number: Int,
        state: String,
    ) = """{
          "id": "id-$number", "number": $number, "title": "差分を読みやすくする", "state": "$state", "isDraft": true,
          "updatedAt": "2026-01-02T03:04:05Z", "author": {"__typename": "Bot", "login": "review-bot"},
          "repository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"}},
          "reviewThreads": ${nodes()}
        }"""
}
