package dev.clomie.octavo.feature.repository

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryNode
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** リポジトリの画面の見出し */
data class RepositoryHead(
    /** GitHub に登録された綴り。リンクから開いたときは、大文字と小文字が違うことがある */
    val ref: RepositoryRef,
    val owner: Actor,
)

class RepositoryApi(
    private val gitHub: GitHubClient,
) {
    suspend fun head(ref: RepositoryRef): RepositoryHead {
        val node =
            gitHub
                .graphql<HeadData>(HEAD_QUERY) {
                    put("owner", ref.owner)
                    put("repo", ref.name)
                }.complete()
                .repository
        return RepositoryHead(node.toRef(), node.owner.toActor())
    }

    private companion object {
        const val HEAD_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) { ${RepositoryNode.FIELDS_OF_REPOSITORY} }
            }
        """
    }
}

@Serializable
private class HeadData(
    val repository: RepositoryNode,
)
