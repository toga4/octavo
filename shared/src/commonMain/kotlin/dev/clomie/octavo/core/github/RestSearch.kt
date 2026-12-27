package dev.clomie.octavo.core.github

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer

/** GraphQL では探せず、REST の検索で探すもの。GitHub は、[Code] を 1 分に 10 回、[Commits] を 1 分に 30 回までしか受け付けない */
enum class RestSearchTarget(
    @PublishedApi internal val path: String,
) {
    /** 既定のブランチにあるファイルの中身 */
    Code("code"),
    Commits("commits"),
}

/**
 * REST の検索の [query] に合うもののうち、[after] の次の [size] 件を読む。
 *
 * REST の一覧は、続きの位置ではなくページの番号で読む。ほかの検索と同じように使えるように、読み終えた番号を位置として渡す。
 * [hasMatches] なら、見つけた文字と、その前後も受け取る。
 */
suspend inline fun <reified T> GitHubClient.searchRest(
    target: RestSearchTarget,
    query: String,
    after: String?,
    size: Int = REST_SEARCH_SIZE,
    hasMatches: Boolean = false,
): FoundPage<T> {
    val page = (after?.toInt() ?: 0) + 1
    val parameters = mapOf("q" to query, "per_page" to "$size", "page" to "$page")
    val path = listOf("search", target.path)
    val deserializer = serializer<RestSearchPage<T>>()
    val found =
        if (hasMatches) get(path, parameters, deserializer, MATCHES) else get(path, parameters, deserializer)
    return found.toPage(page, size)
}

@PublishedApi
internal const val REST_SEARCH_SIZE = 50

@PublishedApi
internal const val MATCHES = "application/vnd.github.text-match+json"

@PublishedApi
@Serializable
internal class RestSearchPage<T>(
    @SerialName("total_count") private val total: Int,
    /** GitHub が、時間切れで探すのをやめた */
    @SerialName("incomplete_results") private val isIncomplete: Boolean = false,
    private val items: List<T>,
) {
    fun toPage(
        page: Int,
        size: Int,
    ): FoundPage<T> {
        val hasNext = items.isNotEmpty() && page * size < minOf(total, SEARCH_LIMIT)
        val error = "GitHub stopped searching early. Some results may be missing".takeIf { isIncomplete }
        return FoundPage(Nodes(items, PageInfo(hasNext, "$page")), total, error)
    }
}
