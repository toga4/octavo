package dev.clomie.octavo.feature.summaries

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PageInfo
import dev.clomie.octavo.core.github.SEARCH_LIMIT
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.listing.CursorPages
import dev.clomie.octavo.core.repository.RepositorySummaryNode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/**
 * 利用者か organization が持つリポジトリ。
 *
 * GraphQL の `repositories` は、名前と言語で絞れない。GitHub の検索は、どちらでも絞れるが、[SEARCH_LIMIT] 件までしか返さない。
 */
class OwnedRepositories(
    private val login: String,
    private val gitHub: GitHubClient,
) : SummarySource {
    override val orders = listOf(SummaryOrder.Updated, SummaryOrder.Stars)

    override fun open(filter: SummaryFilter): SummaryPages {
        var total = 0
        var error: String? = null
        val pages =
            CursorPages { after ->
                val response =
                    gitHub.graphql<SearchData>(SEARCH_QUERY) {
                        put("query", filter.toQuery(login))
                        put("after", after)
                    }
                total = response.readable.search.repositoryCount
                error = response.error
                response.readable.search.toNodes()
            }
        return SummaryPages { number ->
            val list = pages.page(number).map { it.toSummary() }
            SummaryPage(list, isCut = !list.hasMore && total > SEARCH_LIMIT, error)
        }
    }

    /** 最近 push した 100 件の言語。すべてを読むと、リポジトリの多い organization では時間がかかる */
    override suspend fun languages(): List<String> =
        gitHub
            .graphql<LanguagesData>(LANGUAGES_QUERY) { put("login", login) }
            .readable
            .repositoryOwner
            ?.repositories
            ?.firstPage()
            .orEmpty()
            .map { it.primaryLanguage?.name }
            .byFrequency()

    private companion object {
        const val SEARCH_QUERY = """
            query(${'$'}query: String!, ${'$'}after: String) {
              search(query: ${'$'}query, type: REPOSITORY, first: 50, after: ${'$'}after) {
                repositoryCount
                ${Nodes.PAGE_INFO}
                nodes { ... on Repository { ${RepositorySummaryNode.FIELDS} } }
              }
            }
        """
        const val LANGUAGES_QUERY = """
            query(${'$'}login: String!) {
              repositoryOwner(login: ${'$'}login) {
                repositories(first: 100, ownerAffiliations: [OWNER], orderBy: {field: PUSHED_AT, direction: DESC}) {
                  ${Nodes.PAGE_INFO} nodes { primaryLanguage { name } }
                }
              }
            }
        """
    }
}

@Serializable
private class SearchData(
    val search: SearchNode,
)

@Serializable
private class SearchNode(
    val repositoryCount: Int,
    private val nodes: List<RepositorySummaryNode?>,
    private val pageInfo: PageInfo,
) {
    fun toNodes() = Nodes(nodes, pageInfo)
}

@Serializable
private class LanguagesData(
    val repositoryOwner: LanguagesOwner? = null,
)

@Serializable
private class LanguagesOwner(
    val repositories: Nodes<LanguagesRepository>,
)

@Serializable
private class LanguagesRepository(
    val primaryLanguage: LanguageName? = null,
)

@Serializable
private class LanguageName(
    val name: String,
)
