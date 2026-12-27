package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.discussion.CategoryApi
import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelApi
import dev.clomie.octavo.core.pick.ActorChoice
import dev.clomie.octavo.core.query.QueryApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** リポジトリの一覧を絞る候補 */
class ItemFilterApi(
    private val gitHub: GitHubClient,
    private val labelApi: LabelApi,
    private val categoryApi: CategoryApi,
    /** 検索欄に書く条件の値の候補 */
    internal val values: QueryApi,
) {
    suspend fun labels(repository: RepositoryRef): List<Label> = labelApi.all(repository)

    suspend fun categories(repository: RepositoryRef): List<DiscussionCategory> = categoryApi.all(repository)

    /** PR か Issue を書ける人のうち、名前が [word] に合う人。GitHub は、bot を返さない */
    suspend fun people(
        repository: RepositoryRef,
        word: String,
    ): List<ActorChoice> =
        gitHub
            .graphql<PeopleData>(PEOPLE_QUERY) {
                put("owner", repository.owner)
                put("repo", repository.name)
                put("word", word)
            }.complete()
            .repository.mentionableUsers
            .firstPage()
            .map { ActorChoice(it.toActor(), it.displayName) }

    private companion object {
        const val PEOPLE_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}word: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                mentionableUsers(first: 20, query: ${'$'}word) {
                  ${Nodes.PAGE_INFO} nodes { ${ActorNode.USER_FIELDS} }
                }
              }
            }
        """
    }
}

@Serializable
private class PeopleData(
    val repository: PeopleRepository,
)

@Serializable
private class PeopleRepository(
    val mentionableUsers: Nodes<ActorNode>,
)
