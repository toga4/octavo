package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CheckedCommitNode
import dev.clomie.octavo.core.github.CommitNode
import dev.clomie.octavo.core.github.GitActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryNameNode
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.Titled
import dev.clomie.octavo.core.github.commitUrl
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.optional
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.readMarkdown
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** 1 つのコミットの、差分のほかに見出しで見せること */
data class CommitDetail(
    /** コミットの文の、題名より後ろ */
    val message: List<MarkdownBlock>,
    val author: Actor,
    val committedAt: Instant,
    val checks: CheckSummary,
    /** このコミットを含む PR */
    val pulls: List<CommitPull>,
    val parents: List<ParentCommit>,
)

data class CommitPull(
    val ref: PullRequestRef,
    override val title: String,
    val state: PullState,
) : Titled {
    override val url get() = ref.url
}

data class ParentCommit(
    val sha: String,
    val title: String,
)

internal class CommitApi(
    private val gitHub: GitHubClient,
) {
    /** 差分を読むための補助の情報なので、一部の項目が読めなければ省き、何も読めなければ null を返す */
    suspend fun detail(
        repository: RepositoryRef,
        commit: String,
    ): CommitDetail? =
        optional {
            val node =
                gitHub
                    .graphql<CommitData>(COMMIT_QUERY) {
                        put("owner", repository.owner)
                        put("repo", repository.name)
                        put("commit", commit)
                    }.readable
                    .repository
                    ?.commit
            node?.toDetail(CheckSummary.of(node.allChecks()))?.also { detail ->
                gitHub.titles.remember(detail.pulls)
                detail.parents.forEach { gitHub.titles.remember(repository.commitUrl(it.sha), it.title) }
            }
        }

    private suspend fun DetailNode.allChecks() =
        CheckedCommitNode(id, statusCheckRollup = statusCheckRollup).allChecks(gitHub)

    private companion object {
        /** 短い番号でも読めるように、`oid` ではなく `expression` で探す */
        const val COMMIT_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}commit: String!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                object(expression: ${'$'}commit) {
                  ... on Commit {
                    ${CheckedCommitNode.FIELDS}
                    messageHeadline messageBodyHTML committedDate
                    author { ${GitActorNode.FIELDS} }
                    parents(first: 10) { ${Nodes.PAGE_INFO} nodes { oid messageHeadline } }
                    associatedPullRequests(first: 10) {
                      ${Nodes.PAGE_INFO}
                      nodes { number title state isDraft repository { name owner { login } } }
                    }
                  }
                }
              }
            }
        """
    }
}

/**
 * コミットの文は、改行と行頭の空白をそのまま見せる。
 *
 * GitHub は、改行を要素にせず、文字のまま返す。
 * 長い題名は途中で切り、残りを `…` で始まる 1 行目に置く。題名はすべて見せているため、[isTitleCut] ならその行を除く。
 */
internal fun readCommitMessage(
    html: String,
    isTitleCut: Boolean = false,
): List<MarkdownBlock> {
    val lines = html.lines()
    val hasRestOfTitle = isTitleCut && Tag.replace(lines.first(), "").startsWith('…')
    val shown = lines.drop(if (hasRestOfTitle) 1 else 0).dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
    return readMarkdown(
        shown.joinToString("<br>") { Indent.replace(it) { spaces -> "&nbsp;".repeat(spaces.value.length) } },
    )
}

private val Indent = Regex("^ +")
private val Tag = Regex("<[^>]*>")

@Serializable
private class CommitData(
    val repository: CommitRepository? = null,
)

@Serializable
private class CommitRepository(
    @SerialName("object") val commit: DetailNode? = null,
)

@Serializable
private class DetailNode(
    val id: String,
    val statusCheckRollup: CommitNode.Rollup? = null,
    private val messageHeadline: String,
    private val messageBodyHTML: String,
    private val committedDate: Instant,
    private val author: GitActorNode? = null,
    private val parents: Nodes<ParentDetailNode>? = null,
    private val associatedPullRequests: Nodes<AssociatedPullNode>? = null,
) {
    fun toDetail(checks: CheckSummary) =
        CommitDetail(
            message = readCommitMessage(messageBodyHTML, isTitleCut = messageHeadline.endsWith('…')),
            author = author?.toActor() ?: Actor.Ghost,
            committedAt = committedDate,
            checks = checks,
            pulls = associatedPullRequests?.firstPage().orEmpty().map { it.toPull() },
            parents = parents?.firstPage().orEmpty().map { ParentCommit(it.oid, it.messageHeadline) },
        )
}

@Serializable
private class ParentDetailNode(
    val oid: String,
    val messageHeadline: String,
)

@Serializable
private class AssociatedPullNode(
    private val number: Int,
    private val title: String,
    private val state: String,
    private val isDraft: Boolean,
    private val repository: RepositoryNameNode,
) {
    fun toPull() = CommitPull(repository.pull(number), title, PullState.of(state, isDraft))
}
