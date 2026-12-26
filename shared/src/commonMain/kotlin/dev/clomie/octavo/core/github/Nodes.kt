package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable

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
) {
    // 読む権限の無い要素は null になる
    private val readable get() = nodes.filterNotNull()

    /** 最後のページまでの、すべての要素。[loadNext] で、渡した位置の次のページを読む */
    suspend fun all(loadNext: suspend (after: String) -> Nodes<T>): List<T> {
        val values = readable.toMutableList()
        var page = this
        while (page.pageInfo.hasNextPage) {
            page = loadNext(page.pageInfo.endCursor ?: break)
            values += page.readable
        }
        return values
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

        /** `last` と `before` で、後ろから読む一覧の [PAGE_INFO]。次のページは、前にあるページである */
        const val PAGE_INFO_FROM_LAST = "pageInfo { hasNextPage: hasPreviousPage endCursor: startCursor }"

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
