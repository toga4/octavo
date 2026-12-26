package dev.clomie.octavo.core.listing

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.task.TaskRunner

/** すべてを読むには多すぎるため、下まで送るたびに続きを読む一覧。GitHub は、新しいものから順に返す */
data class PagedList<T>(
    val items: List<T>,
    /** 次に読むページの番号。最後まで読んだら null */
    val nextPage: Int?,
    /** 続きを読めなかったときの、GitHub の説明 */
    val moreError: String? = null,
)

/** [PagedReader] が読んだ 1 ページ */
class ListPage<T>(
    val items: List<T>,
    val hasMore: Boolean,
) {
    fun <R> map(transform: (T) -> R) = ListPage(items.map(transform), hasMore)
}

/**
 * [PagedList] を [load] で読み、[onShow] に渡す。[load] は、渡した番号のページを [PAGE_SIZE] 件ずつ読む。
 *
 * [key] は、同じものかを見分ける値である。読んでいる間に新しいものが増えると、同じものを次のページでもう一度読む。
 */
class PagedReader<T : Any>(
    private val tasks: TaskRunner,
    private val key: (T) -> Any,
    private val load: suspend (page: Int) -> ListPage<T>,
    private val onShow: (PagedList<T>?) -> Unit,
) {
    private var list: PagedList<T>? = null

    /** [clear] を呼んだ回数。それより前に始めた読み込みの結果を、捨てるために使う */
    private var generation = 0
    private var isReadingMore = false

    /** 並べる条件が変わったため、読んだものを捨てる */
    fun clear() {
        generation++
        isReadingMore = false
        show(null)
    }

    /** 先頭のページを読み直す。続きを読んだ部分は、読み直した部分とつながるときだけ残す */
    suspend fun reload() {
        val current = generation
        val first = load(1)
        if (current == generation) show(list.joinTo(first))
    }

    /** 続きを読む。読んでいる途中なら、重ねない */
    fun readMore() {
        val from = list ?: return
        val page = from.nextPage ?: return
        if (isReadingMore) return
        isReadingMore = true
        val current = generation
        tasks.readAlongside(
            onFailure = {
                if (current == generation) {
                    isReadingMore = false
                    show(list?.copy(moreError = it.message))
                }
            },
        ) {
            val next = load(page)
            if (current == generation) {
                isReadingMore = false
                append(page, next)
            }
        }
    }

    private fun append(
        page: Int,
        next: ListPage<T>,
    ) {
        val now = list ?: return
        if (now.nextPage == page) {
            show(PagedList((now.items + next.items).distinctBy(key), next.numberAfter(page)))
        } else {
            // 読んでいる間に先頭を読み直し、つながらなくなった
            readMore()
        }
    }

    private fun PagedList<T>?.joinTo(first: ListPage<T>): PagedList<T> {
        val keys = first.items.map(key).toSet()
        val old = this?.items.orEmpty()
        // 続きは、先頭のページの最後のものより後ろである。それより前にあるはずなのに無いものは、消えたか、条件に合わなくなった。
        // 後ろにあったものが、更新されて先頭のページに移ることもある
        val last = first.items.lastOrNull()?.let { last -> old.indexOfLast { key(it) == key(last) } } ?: -1
        val rest = if (last < 0) emptyList() else old.drop(last + 1).filter { key(it) !in keys }
        if (!first.hasMore || rest.isEmpty()) return PagedList(first.items, first.numberAfter(1))
        val items = first.items + rest
        return PagedList(items, this?.nextPage?.let { items.size / PAGE_SIZE + 1 })
    }

    private fun ListPage<T>.numberAfter(page: Int) = if (hasMore) page + 1 else null

    private fun show(next: PagedList<T>?) {
        list = next
        onShow(next)
    }

    companion object {
        const val PAGE_SIZE = 50
    }
}

/** 一覧の最後に置く行。画面に入ると、続きを読む */
fun LazyListScope.moreRow(
    list: PagedList<*>,
    onReadMore: () -> Unit,
) {
    if (list.nextPage == null) return
    item(key = "more") {
        if (list.moreError != null) {
            ErrorRow(list.moreError, onRetry = onReadMore)
        } else {
            val currentOnReadMore by rememberUpdatedState(onReadMore)
            LaunchedEffect(list.nextPage) { currentOnReadMore() }
            Text(
                "読み込み中",
                style = OctavoTheme.type.meta,
                color = OctavoTheme.colors.subtle,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            )
        }
    }
}
