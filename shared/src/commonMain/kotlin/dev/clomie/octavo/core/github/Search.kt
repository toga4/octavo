package dev.clomie.octavo.core.github

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** 検索で見つけたもの */
class Found<T>(
    val items: List<T>,
    /** 組織がこのアプリを認めていないときなど、読めないものがあったときの、GitHub の説明 */
    val error: String?,
)

/** 検索の [query] に合う PR か Issue をすべて探し、[fields] の項目を、更新が新しい順に読む */
suspend inline fun <reified T> GitHubClient.search(
    query: String,
    fields: String,
): Found<T> = readAll { after -> searchPage("$query archived:false sort:updated-desc", fields, after) }

@PublishedApi
internal suspend fun <T> readAll(load: suspend (after: String?) -> FoundPage<T>): Found<T> {
    val first = load(null)
    var error = first.error
    val items =
        first.nodes.all { after ->
            val next = load(after)
            error = error ?: next.error
            next.nodes
        }
    return Found(items, error)
}

/** 検索で見つけたものの 1 ページ */
class FoundPage<T>(
    val nodes: Nodes<T>,
    /** 条件に合う数。GitHub は、そのうちの [SEARCH_LIMIT] 件までを返す */
    val total: Int,
    /** 読めないものがあったときの、GitHub の説明 */
    val error: String?,
) {
    fun <R> map(transform: (T) -> R) = FoundPage(nodes.map(transform), total, error)
}

/** GitHub が検索で返す数の上限 */
const val SEARCH_LIMIT = 1000

/** 検索の [query] に合う PR か Issue のうち、[after] の次の 50 件の、[fields] の項目を読む */
suspend inline fun <reified T> GitHubClient.searchPage(
    query: String,
    fields: String,
    after: String?,
): FoundPage<T> {
    val response =
        graphql<SearchData<T>>(searchQuery(fields)) {
            put("query", query)
            put("after", after)
        }
    return response.readable.search.toPage(response.error)
}

@PublishedApi
internal fun searchQuery(fields: String): String =
    """
    query(${'$'}query: String!, ${'$'}after: String) {
      search(query: ${'$'}query, type: ISSUE, first: 50, after: ${'$'}after) {
        issueCount
        ${Nodes.PAGE_INFO}
        nodes { $fields }
      }
    }
    """

@PublishedApi
@Serializable
internal class SearchData<T>(
    val search: SearchNode<T>,
)

@PublishedApi
@Serializable
internal class SearchNode<T>(
    private val issueCount: Int,
    private val nodes: List<T?>,
    private val pageInfo: PageInfo,
) {
    fun toPage(error: String?) = FoundPage(Nodes(nodes, pageInfo), issueCount, error)
}

/** GraphQL のリポジトリ。問い合わせには [FIELDS] を使う */
@Serializable
class RepositoryNode(
    val name: String,
    val owner: ActorNode,
) {
    fun toRef() = RepositoryRef(owner.toActor().name, name)

    companion object {
        const val FIELDS_OF_REPOSITORY = "name owner { ${ActorNode.FIELDS} }"

        /** PR と Issue から、それを含むリポジトリを読む */
        const val FIELDS = "repository { $FIELDS_OF_REPOSITORY }"
    }
}
