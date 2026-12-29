package dev.clomie.octavo.feature.repository

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.CountNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.WRITERS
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
    /** 開いている Issue と PR の数 */
    val issues: Int = 0,
    val pulls: Int = 0,
    /** 開いている Discussion の数。使わないリポジトリでは null */
    val discussions: Int? = null,
    /** Projects を使う。数を読むには別の許可が要るため、使うかだけを読む */
    val hasProjects: Boolean = false,
)

class RepositoryApi(
    private val gitHub: GitHubClient,
) {
    /** [ref] の見出し。無いか、利用者に見えないリポジトリなら null を返す */
    suspend fun head(ref: RepositoryRef): RepositoryHead? {
        val response =
            gitHub.graphql<HeadData>(HEAD_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.name)
            }
        if (response.errors.any { it.type == "NOT_FOUND" && it.field == "repository" }) return null
        return response.complete().repository?.toHead()
    }

    private companion object {
        const val HEAD_QUERY = $$"""
            query($owner: String!, $repo: String!) {
              repository(owner: $owner, name: $repo) {
                name owner { $${ActorNode.FIELDS} } viewerPermission isArchived
                issues(states: OPEN) { totalCount } pullRequests(states: OPEN) { totalCount }
                hasProjectsEnabled hasDiscussionsEnabled discussions(states: OPEN) { totalCount }
              }
            }
        """
    }
}

@Serializable
private class HeadData(
    val repository: HeadNode? = null,
)

@Serializable
private class HeadNode(
    private val name: String,
    private val owner: ActorNode,
    private val viewerPermission: String? = null,
    private val isArchived: Boolean = false,
    private val issues: CountNode? = null,
    private val pullRequests: CountNode? = null,
    private val hasProjectsEnabled: Boolean = false,
    private val hasDiscussionsEnabled: Boolean = false,
    private val discussions: CountNode? = null,
) {
    fun toHead(): RepositoryHead {
        val owner = owner.toActor()
        return RepositoryHead(
            RepositoryRef(owner.name, name),
            owner,
            canWrite = !isArchived && viewerPermission in WRITERS,
            issues = issues?.totalCount ?: 0,
            pulls = pullRequests?.totalCount ?: 0,
            discussions = if (hasDiscussionsEnabled) discussions?.totalCount ?: 0 else null,
            hasProjects = hasProjectsEnabled,
        )
    }
}
