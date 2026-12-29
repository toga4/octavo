package dev.clomie.octavo.core.github

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64

/**
 * GraphQL の一覧の 1 ページ。
 *
 * 1 回に読める件数には上限があるため、続きがあることに気付かずに捨てないように、要素は続きの扱いを選ぶ関数で読む。
 * 問い合わせには [PAGE_INFO] を必ず含める。
 */
@Serializable
class Nodes<T>(
    private val nodes: List<T?>,
    private val pageInfo: PageInfo,
    /** すべてのページの要素の数。[COUNTED_PAGE_INFO] で問い合わせたときだけ届く */
    private val totalCount: Int? = null,
) {
    // 読む権限の無い要素は null になる
    private val readable get() = nodes.filterNotNull()

    /** 最後のページまでの、すべての要素。[loadNext] で、渡した位置の次のページを読む */
    suspend fun all(loadNext: suspend (after: String) -> Nodes<T>): List<T> {
        val pages = mutableListOf(this)
        pages += countedPages(loadNext)
        while (true) {
            pages += loadNext(pages.last().next ?: break)
        }
        return pages.flatMap { it.readable }
    }

    /**
     * 続きのページを、並べて読む。
     *
     * GitHub は、CI のチェックや PR のファイルの一覧では、そこまでの数を続きの位置にするため、前のページを読む前に、次の位置が分かる。
     * 位置の形は GitHub の文書に無く、一覧によって違う。この形でないか、数を読んでいなければ、何も読まない。
     */
    private suspend fun countedPages(loadNext: suspend (after: String) -> Nodes<T>): List<Nodes<T>> {
        if (totalCount == null || next != positionAfter(nodes.size)) return emptyList()
        return coroutineScope {
            (nodes.size..<totalCount step nodes.size).map { async { loadNext(positionAfter(it)) } }.awaitAll()
        }
    }

    /** このページで [predicate] を満たす数。続きがあれば、欠けていることも伝える */
    fun count(predicate: (T) -> Boolean) = PartialCount(readable.count(predicate), hasMore = pageInfo.hasNextPage)

    /** 要素を [transform] で変える。続きの有無は変えない */
    fun <R> map(transform: (T) -> R) = Nodes(readable.map(transform), pageInfo)

    /** 要素を [transform] で変え、null になったものを除く。続きの有無は変えない */
    fun <R : Any> mapNotNull(transform: (T) -> R?) = Nodes(readable.map(transform), pageInfo)

    /** このページの要素を、逆の順に並べる */
    fun reversed() = Nodes(nodes.asReversed(), pageInfo)

    /** このページの要素。続きを捨ててよいときだけに使う */
    fun firstPage(): List<T> = readable

    /** 続きがあるときの、次のページの位置 */
    val next: String? get() = pageInfo.endCursor.takeIf { pageInfo.hasNextPage }

    companion object {
        const val PAGE_INFO = "pageInfo { hasNextPage endCursor }"

        /** 要素が何ページにもなる一覧で、[all] が続きを並べて読めるように、数も読む */
        const val COUNTED_PAGE_INFO = "totalCount $PAGE_INFO"

        /** `last` と `before` で、後ろから読む一覧の [PAGE_INFO]。次のページは、前にあるページである */
        const val PAGE_INFO_FROM_LAST = "pageInfo { hasNextPage: hasPreviousPage endCursor: startCursor }"

        private fun positionAfter(count: Int) = Base64.encode("$count".encodeToByteArray())

        fun <T> none() = Nodes<T>(emptyList(), PageInfo(hasNextPage = false))
    }
}

@Serializable
class PageInfo(
    val hasNextPage: Boolean,
    val endCursor: String? = null,
)

/** GraphQL の一覧から `last: 1` で読んだ、最後の要素 */
@Serializable
class Last<T>(
    private val nodes: List<T?>,
) {
    val value: T? get() = nodes.lastOrNull()
}

/** 途中まで数えた数。[hasMore] なら、実際にはもっと多いことがある */
data class PartialCount(
    val value: Int,
    val hasMore: Boolean = false,
) {
    override fun toString() = if (hasMore) "$value+" else "$value"
}
