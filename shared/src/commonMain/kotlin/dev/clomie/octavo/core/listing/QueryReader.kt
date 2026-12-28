package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.github.FoundPage
import dev.clomie.octavo.core.github.SEARCH_LIMIT
import dev.clomie.octavo.core.task.TaskRunner

/** 検索の文で見つけたもの */
data class QueryResult<T>(
    /** まだ読んでいないか、検索の文を変えて読み直していれば null */
    val list: PagedList<T>? = null,
    /** 検索の文に合う数 */
    val total: Int = 0,
    /** 読めないものがあったときの、GitHub の説明 */
    val error: String? = null,
) {
    /** GitHub が検索で返す分をすべて読み、まだ残りがある */
    internal val isCut: Boolean get() = list != null && list.nextPage == null && total > SEARCH_LIMIT
}

/** 検索の文に合うものを、[find] で続きまで読み、読むたびに [onChange] に渡す */
class QueryReader<T : Any>(
    private val tasks: TaskRunner,
    key: (T) -> Any,
    /** 検索の文に合うもののうち、渡した位置の次のページを読む */
    private val find: suspend (query: String, after: String?) -> FoundPage<T>,
    private val onChange: (QueryResult<T>) -> Unit,
    /** 今の結果を読んだ検索の文。初めに渡したものは、[reload] を呼ぶまで読まない */
    private var query: String? = null,
) {
    private var result = QueryResult<T>()

    /** 続きの位置は、検索の文ごとに違う */
    private var pages = pagesOf(query.orEmpty())
    private val reader =
        PagedReader(
            tasks,
            key,
            load = { page -> pages.page(page) },
            shown = { result.list },
            onShow = { list -> change { it.copy(list = list) } },
        )

    /** [next] に合うものを探す。同じ文なら、探した結果を残す。検索は 1 分に使える回数が決まっているためである */
    fun search(next: String) {
        if (next == query) return
        query = next
        pages = pagesOf(next)
        reader.clear()
        tasks.reload(reader::reload)
    }

    /** 先頭から読み直す */
    suspend fun reload() = reader.reload()

    fun readMore() = reader.readMore()

    private fun pagesOf(words: String) =
        CursorPages { after ->
            val found = find(words, after)
            // 検索の文を変える前に始めた読み込みが、後から終わることがある
            if (words == query) {
                // 続きを読んでも、前のページの失敗は消さない
                change { it.copy(total = found.total, error = found.error ?: it.error.takeIf { after != null }) }
            }
            found.nodes
        }

    private fun change(transform: (QueryResult<T>) -> QueryResult<T>) {
        result = transform(result)
        onChange(result)
    }
}
