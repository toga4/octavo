package dev.clomie.octavo.core.listing

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.task.TaskRunner

/** すべてを読むには多すぎるため、下まで送るたびに続きを読む一覧 */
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
    /** 続きを位置で読んだ。番号で読む一覧と違い、前に新しいものが増えても、続きの位置はずれない */
    internal val isByCursor: Boolean = false,
) {
    fun <R> map(transform: (T) -> R) = ListPage(items.map(transform), hasMore, isByCursor)
}

/**
 * [PagedList] を [load] で読み、[onShow] に渡す。[load] は、渡した番号のページを読む。
 *
 * 読んだ一覧は [shown] だけが持つ。一覧の中身を別の所で変えても、続きを読んだときに、変える前へ戻さない。
 * [key] は、同じものかを見分ける値である。読んでいる間に新しいものが増えると、同じものを次のページでもう一度読む。
 */
class PagedReader<T : Any>(
    private val tasks: TaskRunner,
    private val key: (T) -> Any,
    private val load: suspend (page: Int) -> ListPage<T>,
    private val shown: () -> PagedList<T>?,
    private val onShow: (PagedList<T>?) -> Unit,
) {
    /** [clear] を呼んだ回数。それより前に始めた読み込みの結果を、捨てるために使う */
    private var generation = 0
    private var isReadingMore = false

    /** 見せている一覧の、最後のページの番号 */
    private var lastPage = 1

    /** 並べる条件が変わったため、読んだものを捨てる */
    fun clear() {
        generation++
        isReadingMore = false
        lastPage = 1
        onShow(null)
    }

    /**
     * 先頭のページを読み直す。
     *
     * 続きを読んだ部分は、[keepsRest] が true で、読み直した部分とつながるときだけ残す。
     */
    suspend fun reload(keepsRest: Boolean = true) {
        val current = generation
        val first = load(1)
        if (current != generation) return
        val rest = if (keepsRest) shown().after(first) else emptyList()
        if (rest.isEmpty()) lastPage = 1
        onShow(shown().joinTo(first, rest))
    }

    /** 見せている所までのすべてのページを、先頭から読み直す。見せるのは呼び出し側である */
    suspend fun readShown(): PagedList<T> {
        val current = generation
        val count = shown()?.items?.size ?: 0
        val items = mutableListOf<T>()
        var page = 0
        var nextPage: Int?
        do {
            val next = load(++page)
            items += next.items
            nextPage = next.numberAfter(page)
        } while (nextPage != null && items.size < count)
        // 読んでいる間に、並べる条件が変わった
        if (current != generation) return readShown()
        lastPage = page
        return PagedList(items.distinctBy(key), nextPage)
    }

    /** 新しいものが最後に増える一覧で、最後に読んだページから終わりまでを読む */
    suspend fun readToEnd() {
        val current = generation
        val tail = mutableListOf<T>()
        var page = lastPage - 1
        do {
            val next = load(++page)
            tail += next.items
        } while (next.hasMore)
        if (current != generation) return
        lastPage = page
        val keys = tail.mapTo(mutableSetOf(), key)
        val before = shown()?.items.orEmpty().filter { key(it) !in keys }
        onShow(PagedList(before + tail.distinctBy(key), nextPage = null))
    }

    /** 続きを読む。読んでいる途中なら、重ねない */
    fun readMore() {
        val page = shown()?.nextPage ?: return
        if (isReadingMore) return
        isReadingMore = true
        val current = generation
        tasks.readAlongside(
            onFailure = {
                if (current == generation) {
                    isReadingMore = false
                    onShow(shown()?.copy(moreError = it.message))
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
        val now = shown() ?: return
        if (now.nextPage == page) {
            lastPage = page
            onShow(PagedList((now.items + next.items).distinctBy(key), next.numberAfter(page)))
        } else {
            // 読んでいる間に先頭を読み直し、つながらなくなった
            readMore()
        }
    }

    /** 読み直した先頭のページ [first] の後ろに、そのまま続けられる部分 */
    private fun PagedList<T>?.after(first: ListPage<T>): List<T> {
        if (!first.hasMore) return emptyList()
        val keys = first.items.map(key).toSet()
        val old = this?.items.orEmpty()
        // 続きは、先頭のページの最後のものより後ろである。それより前にあるはずなのに無いものは、消えたか、条件に合わなくなった。
        // 後ろにあったものが、更新されて先頭のページに移ることもある
        val last = first.items.lastOrNull()?.let { last -> old.indexOfLast { key(it) == key(last) } } ?: -1
        return if (last < 0) emptyList() else old.drop(last + 1).filter { key(it) !in keys }
    }

    private fun PagedList<T>?.joinTo(
        first: ListPage<T>,
        rest: List<T>,
    ): PagedList<T> {
        if (rest.isEmpty()) return PagedList(first.items, first.numberAfter(1))
        val items = first.items + rest
        val next = this?.nextPage?.let { if (first.isByCursor) it else items.size / PAGE_SIZE + 1 }
        return PagedList(items, next)
    }

    private fun ListPage<T>.numberAfter(page: Int) = if (hasMore) page + 1 else null

    companion object {
        /** 番号で読む一覧の、1 ページの件数 */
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
            LoadingRow()
        }
    }
}

/** 一覧を読み終えるまで、その所に置く行 */
@Composable
fun LoadingRow(modifier: Modifier = Modifier) =
    Text(
        "Loading",
        style = OctavoTheme.type.meta,
        color = OctavoTheme.colors.subtle,
        modifier = modifier.padding(horizontal = 12.dp, vertical = 11.dp),
    )
