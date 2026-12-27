package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.TaskRunner

/** 並び順を変えられる一覧の、読んだ所まで */
data class ArrangedList<T>(
    val order: ActivityOrder,
    /** [order] の順。まだ読んでいなければ null */
    val list: PagedList<T>? = null,
)

/**
 * コメントのように、新しい順と古い順のどちらでも読める一覧を少しずつ読み、変わるたびに [onShow] に渡す。
 *
 * [load] は、並び順と続きの位置を受け取って 1 ページを読む。
 */
class ArrangedReader<T : Any>(
    tasks: TaskRunner,
    order: ActivityOrder,
    key: (T) -> Any,
    private val load: suspend (order: ActivityOrder, after: String?) -> Nodes<T>,
    private val onShow: (ArrangedList<T>) -> Unit,
) {
    private var shown = ArrangedList<T>(order)

    /** 並び順ごとに作り直す。前の並び順の続きを読んでいる途中でも、続きの位置が混ざらない */
    private var pages = pagesOf(order)
    private val reader: PagedReader<T> =
        PagedReader(
            tasks,
            key,
            load = { number -> pages.page(number) },
            shown = { changes.loaded },
            onShow = { list -> changes.receive(list) },
        )
    private val changes: InstantChanges<PagedList<T>> =
        InstantChanges(tasks, load = { reader.readShown() }) { list -> show(shown.copy(list = list)) }

    /** 利用者が頼んだために、先頭から読み直す */
    suspend fun restart() = reader.reload(keepsRest = false)

    /** 前に読んだ後に増えたものを読む。古い順では、最後まで見せていたときと、[toEnd] が true のときだけ読む */
    suspend fun readNew(toEnd: Boolean = false) {
        val list = shown.list
        when {
            list == null || shown.order == ActivityOrder.NewestFirst -> reader.reload()
            toEnd || list.nextPage == null -> reader.readToEnd()
        }
    }

    /** 見せている所を、すべて読み直す */
    suspend fun readAgain() = changes.reload()

    fun readMore() = reader.readMore()

    /** 並べ替える。すべて読んでいれば、読み直すのを待たずに見せる。順が変わらなければ false を返す */
    fun arrange(order: ActivityOrder): Boolean {
        if (order == shown.order) return false
        val all = changes.loaded?.takeIf { it.nextPage == null }
        pages = pagesOf(order)
        show(ArrangedList(order))
        reader.clear()
        if (all != null) changes.receive(PagedList(all.items.asReversed(), nextPage = null))
        return true
    }

    /** 読んだものをそれぞれ [change] で変えて見せ、[send] で送る。null にしたものは除く。GitHub の応答は待たない */
    fun change(
        change: (T) -> T?,
        send: suspend () -> Unit,
    ) = changes.perform({ it.copy(items = it.items.mapNotNull(change)) }, send = send)

    private fun pagesOf(order: ActivityOrder) = CursorPages { after -> load(order, after) }

    private fun show(next: ArrangedList<T>) {
        shown = next
        onShow(next)
    }
}
