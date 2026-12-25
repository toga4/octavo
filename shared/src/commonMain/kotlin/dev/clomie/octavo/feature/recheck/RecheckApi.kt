package dev.clomie.octavo.feature.recheck

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.fileLines
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.SerialName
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

/** PR と、そのすべてのコミット */
class PullHistory(
    val headCommit: String,
    /** 自分が作った PR */
    val isMine: Boolean,
    /** 新しい順 */
    val commits: List<Commit>,
) {
    /** [commit] より後のコミットが 1 つだけなら、そのコミット */
    fun onlyCommitAfter(commit: String?): String? =
        commits.firstOrNull()?.sha?.takeIf { commit != null && commits.getOrNull(1)?.sha == commit }
}

/** 続いた行と、それを最後に変えたコミット */
class BlameRange(
    val lines: IntRange,
    val commit: String,
    val committedAt: Instant,
)

class RecheckApi(
    private val gitHub: GitHubClient,
) {
    suspend fun load(ref: PullRequestRef): PullHistory {
        val pull = page(ref, after = null)
        val commits = pull.commits.all { after -> page(ref, after).commits }
        return PullHistory(pull.headRefOid, pull.viewerDidAuthor, commits.map { it.commit.toCommit() }.asReversed())
    }

    /** [commit] の時点の [path] の行。コミットかファイルが無ければ null */
    suspend fun lines(
        ref: PullRequestRef,
        commit: String,
        path: String,
    ): List<String>? =
        try {
            gitHub.fileLines(ref, commit, path)
        } catch (e: GitHubException.BadStatus) {
            if (e.status == NOT_FOUND) null else throw e
        }

    /** [commit] の時点の [path] の行を、それぞれどのコミットが最後に変えたか */
    suspend fun blame(
        ref: PullRequestRef,
        commit: String,
        path: String,
    ): List<BlameRange> =
        gitHub
            .graphql<BlameData>(BLAME_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("commit", commit)
                put("path", path)
            }.complete()
            .repository.commit
            ?.blame
            ?.ranges
            .orEmpty()
            .map { it.toRange() }

    private suspend fun page(
        ref: PullRequestRef,
        after: String?,
    ): CommitsPull =
        gitHub
            .graphql<CommitsData>(COMMITS_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                put("after", after)
            }.complete()
            .repository.pullRequest

    private companion object {
        const val NOT_FOUND = 404

        const val BLAME_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}commit: GitObjectID!, ${'$'}path: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                object(oid: ${'$'}commit) {
                  ... on Commit {
                    blame(path: ${'$'}path) { ranges { startingLine endingLine commit { oid committedDate } } }
                  }
                }
              }
            }
        """

        const val COMMITS_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}after: String) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequest(number: ${'$'}number) {
                  headRefOid viewerDidAuthor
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
    val headRefOid: String,
    val viewerDidAuthor: Boolean,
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

@Serializable
private class BlameData(
    val repository: BlameRepository,
)

@Serializable
private class BlameRepository(
    @SerialName("object") val commit: BlamedCommitNode? = null,
)

@Serializable
private class BlamedCommitNode(
    val blame: BlameNode? = null,
)

@Serializable
private class BlameNode(
    val ranges: List<BlameRangeNode>,
)

@Serializable
private class BlameRangeNode(
    private val startingLine: Int,
    private val endingLine: Int,
    private val commit: ChangerNode,
) {
    fun toRange() = BlameRange(startingLine..endingLine, commit.oid, commit.committedDate)
}

@Serializable
private class ChangerNode(
    val oid: String,
    val committedDate: Instant,
)
