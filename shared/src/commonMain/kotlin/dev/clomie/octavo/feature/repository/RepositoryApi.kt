package dev.clomie.octavo.feature.repository

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** リポジトリの画面の見出し */
data class RepositoryHead(
    /** GitHub に登録された綴り。リンクから開いたときは、大文字と小文字が違うことがある */
    val ref: RepositoryRef,
    val owner: Actor,
    /** 利用者が push でき、ワークフローも動かせる */
    val canWrite: Boolean,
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
        return node.toHead()
    }

    private companion object {
        const val HEAD_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                name owner { ${ActorNode.FIELDS} } viewerPermission isArchived
              }
            }
        """
    }
}

@Serializable
private class HeadData(
    val repository: HeadNode,
)

@Serializable
private class HeadNode(
    private val name: String,
    private val owner: ActorNode,
    private val viewerPermission: String? = null,
    private val isArchived: Boolean = false,
) {
    fun toHead(): RepositoryHead {
        val owner = owner.toActor()
        return RepositoryHead(
            RepositoryRef(owner.name, name),
            owner,
            canWrite = !isArchived && viewerPermission in setOf("ADMIN", "MAINTAIN", "WRITE"),
        )
    }
}
