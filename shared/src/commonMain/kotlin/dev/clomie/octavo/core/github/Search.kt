package dev.clomie.octavo.core.github

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** 検索で見つけたもの */
class Found<T>(
    val items: List<T>,
    /** 組織がこのアプリを認めていないときなど、読めないものがあったときの、GitHub の説明 */
    val error: String?,
)

/** 検索の [query] に合う PR か Issue をすべて探し、[fields] の項目を、更新が新しい順に読む */
suspend fun <T> GitHubClient.search(
    query: String,
    fields: String,
    serializer: KSerializer<T>,
): Found<T> {
    var error: String? = null

    suspend fun page(after: String?): Nodes<T> {
        val variables =
            buildJsonObject {
                put("query", "$query archived:false sort:updated-desc")
                put("after", after)
            }
        val response = graphql(searchQuery(fields), variables, SearchData.serializer(serializer))
        error = error ?: response.error
        return response.readable.search
    }
    val items = page(after = null).all(::page)
    return Found(items, error)
}

private fun searchQuery(fields: String) =
    """
    query(${'$'}query: String!, ${'$'}after: String) {
      search(query: ${'$'}query, type: ISSUE, first: 50, after: ${'$'}after) {
        ${Nodes.PAGE_INFO}
        nodes { $fields }
      }
    }
    """

@Serializable
private class SearchData<T>(
    val search: Nodes<T>,
)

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
