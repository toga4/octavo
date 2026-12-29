package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.graphql
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** PR の両端のコミットと、自分が作ったか。PR の途中からの差分が、先端まで見せているかを調べる */
@Serializable
internal class PullEnds(
    @SerialName("baseRefOid") val base: String,
    @SerialName("headRefOid") val head: String,
    @SerialName("viewerDidAuthor") val isMine: Boolean,
) {
    companion object {
        const val FIELDS = "baseRefOid headRefOid viewerDidAuthor"
    }
}

internal suspend fun GitHubClient.pullEnds(pull: PullRequestRef): PullEnds =
    graphql<PullEndsData>(QUERY) {
        put("owner", pull.owner)
        put("repo", pull.repo)
        put("number", pull.number)
    }.complete()
        .repository.pullRequest

/** PR [ends] の中の差分にする */
internal fun Diff.within(ends: PullEnds): Diff = copy(isMine = ends.isMine, isAtHead = headCommit == ends.head)

private const val QUERY = $$"""
    query($owner: String!, $repo: String!, $number: Int!) {
      repository(owner: $owner, name: $repo) {
        pullRequest(number: $number) { $${PullEnds.FIELDS} }
      }
    }
"""

@Serializable
private class PullEndsData(
    val repository: PullEndsRepository,
)

@Serializable
private class PullEndsRepository(
    val pullRequest: PullEnds,
)
