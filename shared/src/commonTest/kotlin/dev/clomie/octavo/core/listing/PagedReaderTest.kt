package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PageInfo
import dev.clomie.octavo.core.listing.PagedReader.Companion.PAGE_SIZE
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class PagedReaderTest {
    /** GitHub にある番号。新しいものから順に並ぶ */
    private var all = (120 downTo 1).toList()
    private var list: PagedList<Int>? = null
    private val pages = mutableListOf<Int>()

    /** 次の読み込みを、完了するまで待たせる */
    private var gate: CompletableDeferred<Unit>? = null
    private var isBroken = false

    @Test
    fun readsToEnd() =
        runTest {
            val reader = reader()
            reader.reload()
            assertEquals(all.take(PAGE_SIZE) to 2, list?.items to list?.nextPage)

            readMore(reader)
            readMore(reader)

            assertEquals(all to null, list?.items to list?.nextPage)
            readMore(reader)
            assertEquals(listOf(1, 2, 3), pages)
        }

    /** 更新が新しい順の一覧では、後ろのページのものが先頭へ移る。間にあるものは消さない */
    @Test
    fun keepsItemsBetweenWhenOneMovesToTop() =
        runTest {
            val reader = reader()
            reader.reload()
            readMore(reader)
            all = listOf(41) + (all - 41)

            reader.reload()

            assertEquals(all.take(2 * PAGE_SIZE) to 3, list?.items to list?.nextPage)
            readMore(reader)
            assertEquals(all, list?.items)
        }

    /** 読んでいる間に増えると、後ろのものは次のページへずれる */
    @Test
    fun readsEachOnceWhileListGrows() =
        runTest {
            val reader = reader()
            reader.reload()
            all = (123 downTo 1).toList()

            readMore(reader)
            assertEquals((120 downTo 24).toList(), list?.items)
            reader.reload()
            assertEquals((123 downTo 24).toList(), list?.items)
            readMore(reader)

            assertEquals(all to null, list?.items to list?.nextPage)
        }

    /** 条件に合わなくなったものは、読み直すと消える */
    @Test
    fun dropsItemsGoneFromFirstPage() =
        runTest {
            val reader = reader()
            reader.reload()
            readMore(reader)
            all = all - listOf(120, 100)

            reader.reload()

            assertEquals(all.take(98), list?.items)
            readMore(reader)
            readMore(reader)
            assertEquals(all, list?.items)
        }

    /** 長く開いていなかった間に多く増えると、間が抜けるため、つながらない部分を捨てる */
    @Test
    fun dropsRestWhenItNoLongerJoins() =
        runTest {
            val reader = reader()
            reader.reload()
            readMore(reader)
            all = (300 downTo 1).toList()

            reader.reload()

            assertEquals(all.take(PAGE_SIZE) to 2, list?.items to list?.nextPage)
        }

    @Test
    fun readsMoreAgainWhenFirstPageChangedMeanwhile() =
        runTest {
            val reader = reader()
            reader.reload()
            readMore(reader)
            all = (300 downTo 1).toList()
            val slow = CompletableDeferred<Unit>().also { gate = it }
            reader.readMore()
            advanceUntilIdle()

            gate = null
            reader.reload()
            slow.complete(Unit)
            advanceUntilIdle()

            assertEquals(all.take(2 * PAGE_SIZE), list?.items)
        }

    @Test
    fun ignoresResultsReadBeforeClearing() =
        runTest {
            val reader = reader()
            reader.reload()
            val slow = CompletableDeferred<Unit>().also { gate = it }
            reader.readMore()
            advanceUntilIdle()

            reader.clear()
            assertNull(list)
            gate = null
            all = listOf(7)
            reader.reload()
            slow.complete(Unit)
            advanceUntilIdle()

            assertEquals(listOf(7), list?.items)
        }

    @Test
    fun retriesAfterFailure() =
        runTest {
            val reader = reader()
            reader.reload()
            isBroken = true

            readMore(reader)
            assertEquals("Server Error", list?.moreError)
            assertEquals(PAGE_SIZE, list?.items?.size)
            isBroken = false
            readMore(reader)

            assertNull(list?.moreError)
            assertEquals(2 * PAGE_SIZE, list?.items?.size)
        }

    /** 位置で読む一覧の続きは、新しいものが増えてもずれない。件数から続きの番号を決めると、まだ読んでいないものを読み飛ばす */
    @Test
    fun keepsPlaceOfCursorWhileListGrows() =
        runTest {
            val cursors = CursorPages { after -> nodesAfter(after?.toInt()) }
            val reader = reader { cursors.page(it) }
            reader.reload()
            readMore(reader)
            repeat(2) {
                all = (all.first() + 40 downTo 1).toList()
                reader.reload()
            }
            assertEquals((200 downTo 21).toList(), list?.items)

            readMore(reader)

            assertEquals(all to null, list?.items to list?.nextPage)
        }

    /** 一覧の中身を別の所で変えても、続きを読んだときに、変える前へ戻さない */
    @Test
    fun keepsChangeMadeElsewhere() =
        runTest {
            val reader = reader()
            reader.reload()
            list = list?.copy(items = list?.items.orEmpty() - 120)

            readMore(reader)

            assertEquals(all.take(2 * PAGE_SIZE) - 120, list?.items)
        }

    @Test
    fun readsShownPagesAgain() =
        runTest {
            val reader = reader()
            reader.reload()
            readMore(reader)
            all = all - 100
            pages.clear()

            val read = reader.readShown()

            assertEquals(all.take(2 * PAGE_SIZE) to 3, read.items to read.nextPage)
            assertEquals(listOf(1, 2), pages)
        }

    /** 新しいものが最後に増える一覧では、最後のページから先だけを読む */
    @Test
    fun readsWhatIsAddedAtEnd() =
        runTest {
            all = (1..60).toList()
            val reader = reader()
            reader.reload()
            readMore(reader)
            all = (1..110).toList()
            pages.clear()

            reader.readToEnd()

            assertEquals(all to null, list?.items to list?.nextPage)
            assertEquals(listOf(2, 3), pages)
        }

    @Test
    fun dropsRestWhenRestarting() =
        runTest {
            val reader = reader()
            reader.reload()
            readMore(reader)

            reader.reload(keepsRest = false)

            assertEquals(all.take(PAGE_SIZE) to 2, list?.items to list?.nextPage)
        }

    /** [after] より後ろの 1 ページ */
    private fun nodesAfter(after: Int?): Nodes<Int> {
        val rest = all.filter { after == null || it < after }
        val items = rest.take(PAGE_SIZE)
        return Nodes(items, PageInfo(hasNextPage = rest.size > items.size, endCursor = "${items.last()}"))
    }

    private fun TestScope.readMore(reader: PagedReader<Int>) {
        reader.readMore()
        // 画面に続けて入っても、重ねて読まない
        reader.readMore()
        advanceUntilIdle()
    }

    /** [load] を渡さなければ、番号で読む */
    private fun TestScope.reader(load: suspend (Int) -> ListPage<Int> = ::numbered) =
        PagedReader(
            TaskRunner(this) {},
            key = { it },
            load = load,
            shown = { list },
            onShow = { list = it },
        )

    private suspend fun numbered(page: Int): ListPage<Int> {
        pages += page
        val items = all.drop((page - 1) * PAGE_SIZE).take(PAGE_SIZE)
        gate?.await()
        if (isBroken) throw GitHubException.BadStatus(500, "Server Error")
        return ListPage(items, hasMore = page * PAGE_SIZE < all.size)
    }
}
