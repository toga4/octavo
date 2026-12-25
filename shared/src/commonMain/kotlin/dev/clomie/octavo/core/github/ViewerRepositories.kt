package dev.clomie.octavo.core.github

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 利用者がかかわる、保管 (archive) していないリポジトリをすべて探し、[fields] の項目を、最後に push があったものから順に読む。
 *
 * [condition] には、GraphQL の `repositories` に足す絞り込みを渡す。
 */
suspend fun <T> GitHubClient.viewerRepositories(
    fields: String,
    serializer: KSerializer<T>,
    condition: String,
): List<T> {
    suspend fun page(after: String?): Nodes<T> =
        graphql(
            repositoriesQuery(fields, condition),
            buildJsonObject { put("after", after) },
            ViewerData.serializer(serializer),
        ).complete().viewer.repositories
    return page(after = null).all(::page)
}

private fun repositoriesQuery(
    fields: String,
    condition: String,
) = """
    query(${'$'}after: String) {
      viewer {
        repositories(
          first: 100, after: ${'$'}after, isArchived: false $condition
          affiliations: [OWNER, COLLABORATOR, ORGANIZATION_MEMBER],
          ownerAffiliations: [OWNER, COLLABORATOR, ORGANIZATION_MEMBER],
          orderBy: {field: PUSHED_AT, direction: DESC}
        ) {
          ${Nodes.PAGE_INFO}
          nodes { $fields }
        }
      }
    }
    """

@Serializable
private class ViewerData<T>(
    val viewer: ViewerNode<T>,
)

@Serializable
private class ViewerNode<T>(
    val repositories: Nodes<T>,
)
