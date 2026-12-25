package dev.clomie.octavo.feature.recheck

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** PR のコミット 1 つ */
data class Commit(
    val sha: String,
    /** コミットの文の 1 行目 */
    val title: String,
    val author: Actor,
    val committedAt: Instant,
    val additions: Int,
    val deletions: Int,
)

class CommitsApi(
    private val gitHub: GitHubClient,
) {
    /** PR のコミットを、新しい順にすべて読む */
    suspend fun load(ref: PullRequestRef): List<Commit> =
        page(ref, after = null).all { after -> page(ref, after) }.map { it.commit.toCommit() }.asReversed()

    private suspend fun page(
        ref: PullRequestRef,
        after: String?,
    ): Nodes<PullCommitNode> =
        gitHub
            .graphql<CommitsData>(COMMITS_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                put("after", after)
            }.complete()
            .repository.pullRequest.commits

    private companion object {
        const val COMMITS_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequest(number: ${'$'}number) {
                  commits(first: 100, after: ${'$'}after) {
                    ${Nodes.PAGE_INFO}
                    nodes {
                      commit {
                        oid messageHeadline committedDate additions deletions
                        author { name avatarUrl(size: 64) user { ${ActorNode.FIELDS} } }
                      }
                    }
                  }
                }
              }
            }
        """
    }
}

@Serializable
private class CommitsData(
    val repository: CommitsRepository,
)

@Serializable
private class CommitsRepository(
    val pullRequest: CommitsPull,
)

@Serializable
private class CommitsPull(
    val commits: Nodes<PullCommitNode>,
)

@Serializable
private class PullCommitNode(
    val commit: CommitDetailNode,
)

@Serializable
private class CommitDetailNode(
    private val oid: String,
    private val messageHeadline: String,
    private val committedDate: Instant,
    private val additions: Int,
    private val deletions: Int,
    private val author: GitActorNode? = null,
) {
    fun toCommit() = Commit(oid, messageHeadline, author?.toActor() ?: Actor.Ghost, committedDate, additions, deletions)
}

/** コミットに書かれた作者。メールアドレスが GitHub の利用者のものでなければ、[user] は null になる */
@Serializable
private class GitActorNode(
    private val name: String? = null,
    private val avatarUrl: String? = null,
    private val user: ActorNode? = null,
) {
    fun toActor() = user?.toActor() ?: name?.let { Actor(it, avatarUrl, isPerson = true) }
}
