package dev.clomie.octavo.feature.recheck

import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.fileLines
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** 続いた行と、それを最後に変えたコミット */
class BlameRange(
    val lines: IntRange,
    val commit: String,
    val committedAt: Instant,
)

class RecheckApi(
    private val gitHub: GitHubClient,
) {
    /** [commit] の時点の [path] の行。コミットかファイルが無ければ null */
    suspend fun lines(
        ref: PullRequestRef,
        commit: String,
        path: String,
    ): List<String>? =
        try {
            gitHub.fileLines(ref.repository, commit, path)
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
    }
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
