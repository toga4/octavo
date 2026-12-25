package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CommitNode
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Last
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.ReviewNode
import dev.clomie.octavo.core.github.ReviewRequestNode
import dev.clomie.octavo.core.github.ReviewThreadNode
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.github.allChecks
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.toggleTask
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.reaction.ReactionGroupNode
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.reaction.setReaction
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Instant

data class Pull(
    val id: String,
    val ref: PullRequestRef,
    val title: String,
    val body: List<MarkdownBlock>,
    val reactions: Reactions,
    val state: PullState,
    val author: Actor,
    val createdAt: Instant,
    val head: String,
    val base: String,
    val additions: Int,
    val deletions: Int,
    val changedFiles: Int,
    val checks: CheckSummary,
    val reviewers: List<Reviewer>,
    /** レビューの承認が要らないときは null */
    val isReviewSatisfied: Boolean?,
    val unresolvedThreads: PartialCount,
    val commits: Int,
    val labels: List<PullLabel>,
    val canUpdate: Boolean,
    /** 自分が作った PR */
    val isMine: Boolean,
    /** 先端のコミット */
    val headCommit: String,
    /** 読めない項目があったときの、GitHub の説明 */
    val error: String? = null,
) {
    /** 本文を変えられないときは null */
    val editableBody: EditableBody? get() = if (canUpdate) EditableBody(EditableBody.Kind.Pull, id) else null
}

/** PR の状態の変更 */
enum class PullChange(
    internal val mutation: String,
) {
    Ready("markPullRequestReadyForReview"),
    ConvertToDraft("convertPullRequestToDraft"),
    Close("closePullRequest"),
    Reopen("reopenPullRequest"),
}

val PullState.changes: List<PullChange>
    get() =
        when (this) {
            PullState.Draft -> listOf(PullChange.Ready, PullChange.Close)
            PullState.Open -> listOf(PullChange.ConvertToDraft, PullChange.Close)
            PullState.Closed -> listOf(PullChange.Reopen)
            PullState.Merged -> emptyList()
        }

class PullApi(
    private val gitHub: GitHubClient,
) {
    suspend fun load(ref: PullRequestRef): Pull {
        val response =
            gitHub.graphql<PullData>(PULL_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
            }
        val node = response.readable.repository.pullRequest
        val checks = node.lastCommit.allChecks(gitHub, node.id)
        return node.toPull(ref, CheckSummary.of(checks)).copy(error = response.error)
    }

    suspend fun changeState(
        change: PullChange,
        pull: Pull,
    ) = gitHub.mutate(change.mutation) { put("pullRequestId", pull.id) }

    suspend fun setReaction(
        pull: Pull,
        kind: ReactionKind,
        isOn: Boolean,
    ) = gitHub.setReaction(pull.id, kind, isOn)

    /** [body] の、画面に見せていた [shown] の [index] 番目のチェックボックスを切り替える */
    suspend fun toggleTask(
        body: EditableBody,
        shown: List<MarkdownTask>,
        index: Int,
    ) = gitHub.toggleTask(body, shown, index)

    private companion object {
        const val PULL_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequest(number: ${'$'}number) {
                  id title bodyHTML state isDraft createdAt additions deletions changedFiles
                  headRefName headRefOid baseRefName reviewDecision viewerCanUpdate viewerDidAuthor
                  ${ReactionGroupNode.FIELDS}
                  author { ${ActorNode.FIELDS} }
                  ${Reviewer.FIELDS}
                  ${ReviewThreadNode.FIELDS}
                  labels(first: 100) { ${Nodes.PAGE_INFO} nodes { name color } }
                  commits { totalCount }
                  lastCommit: commits(last: 1) { ${CommitNode.FIELDS_WITH_REQUIRED} }
                }
              }
            }
        """
    }
}

@Serializable
private class PullData(
    val repository: RepositoryNode,
)

@Serializable
private class RepositoryNode(
    val pullRequest: PullNode,
)

@Serializable
private class PullNode(
    val id: String,
    val title: String,
    val bodyHTML: String,
    val state: String,
    val isDraft: Boolean,
    val createdAt: Instant,
    val additions: Int,
    val deletions: Int,
    val changedFiles: Int,
    val headRefName: String,
    val headRefOid: String,
    val baseRefName: String,
    val reviewDecision: String? = null,
    val viewerCanUpdate: Boolean,
    val viewerDidAuthor: Boolean,
    val viewerCanReact: Boolean,
    val reactionGroups: List<ReactionGroupNode>? = null,
    val author: ActorNode? = null,
    val reviewRequests: Nodes<ReviewRequestNode>? = null,
    val latestOpinionatedReviews: Nodes<ReviewNode>? = null,
    val reviewThreads: Nodes<ReviewThreadNode>,
    val labels: Nodes<LabelNode>? = null,
    val commits: Count,
    val lastCommit: Last<CommitNode>,
) {
    fun toPull(
        ref: PullRequestRef,
        checks: CheckSummary,
    ) = Pull(
        id = id,
        ref = ref,
        title = title,
        body = readMarkdown(bodyHTML),
        reactions = ReactionGroupNode.toReactions(id, viewerCanReact, reactionGroups),
        state =
            when {
                state == "MERGED" -> PullState.Merged
                state == "CLOSED" -> PullState.Closed
                isDraft -> PullState.Draft
                else -> PullState.Open
            },
        author = author?.toActor() ?: Actor.Ghost,
        createdAt = createdAt,
        head = headRefName,
        base = baseRefName,
        additions = additions,
        deletions = deletions,
        changedFiles = changedFiles,
        checks = checks,
        reviewers = Reviewer.of(reviewRequests, latestOpinionatedReviews),
        isReviewSatisfied = reviewDecision?.let { it == "APPROVED" },
        unresolvedThreads = ReviewThreadNode.countUnresolved(reviewThreads),
        commits = commits.totalCount,
        // 1 ページに収まらないほど多いラベルは、並べても読めないため捨てる
        labels = labels?.firstPage().orEmpty().map { PullLabel(it.name, LabelColor.parse(it.color)) },
        canUpdate = viewerCanUpdate,
        isMine = viewerDidAuthor,
        headCommit = headRefOid,
    )
}

@Serializable
private class LabelNode(
    val name: String,
    val color: String,
)

@Serializable
private class Count(
    val totalCount: Int,
)
