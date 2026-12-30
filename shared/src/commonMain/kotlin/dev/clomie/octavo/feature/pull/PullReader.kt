package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.attribute.Attributes
import dev.clomie.octavo.core.attribute.MilestoneNode
import dev.clomie.octavo.core.attribute.toAssignees
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CommitNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GraphQlResponse
import dev.clomie.octavo.core.github.Last
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.ReviewNode
import dev.clomie.octavo.core.github.ReviewRequestNode
import dev.clomie.octavo.core.github.ReviewThreadNode
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.github.WRITERS
import dev.clomie.octavo.core.github.allChecks
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.issue.issueStatuses
import dev.clomie.octavo.core.item.ItemControlApi
import dev.clomie.octavo.core.item.ItemControls
import dev.clomie.octavo.core.item.LockReason
import dev.clomie.octavo.core.label.LabelNode
import dev.clomie.octavo.core.markdown.MarkdownHtml
import dev.clomie.octavo.core.reaction.ReactionGroupNode
import dev.clomie.octavo.core.relation.LinkedNode
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedIssueNode
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import kotlin.time.Instant

/** 概要に見せる PR を読む。Project とアーティファクトは含まない */
internal class PullReader(
    private val gitHub: GitHubClient,
) {
    suspend fun read(ref: PullRequestRef): Pull =
        coroutineScope {
            val checked = async { query<CheckedData>(CHECKS_QUERY, ref) }
            val checks = async { checked.await().readable.allChecks() }
            val response = query<PullData>(PULL_QUERY, ref)
            val repository = response.readable.repository
            val issues = async { closingIssues(repository.pullRequest) }
            val base = async { repository.pullRequest.readMergeBase(ref) }
            val pull = repository.toPull(ref, checks.await(), base.await())
            pull.copy(
                checks = pull.checks.copy(held = checked.await().readable.countHeldRuns()),
                closingIssues = issues.await(),
                error = response.reason ?: checked.await().reason,
            )
        }

    private suspend fun CheckedData.allChecks(): List<CheckNode> =
        repository.pullRequest.let { it.lastCommit.allChecks(gitHub, it.id) }

    private fun CheckedData.countHeldRuns(): Int =
        repository.pullRequest.lastCommit.value
            ?.heldRuns
            .orEmpty()
            .size

    /** 読めなかったものがある理由。無くても概要を使えるものは除く */
    private val GraphQlResponse<*>.reason: String?
        get() = errors.firstOrNull { it.field !in BaseRefNode.OPTIONAL_FIELDS }?.message

    private suspend inline fun <reified T> query(
        text: String,
        ref: PullRequestRef,
    ): GraphQlResponse<T> =
        gitHub.graphql(text) {
            put("owner", ref.owner)
            put("repo", ref.repo)
            put("number", ref.number)
        }

    private suspend fun RepositoryNode.toPull(
        ref: PullRequestRef,
        checks: List<CheckNode>,
        base: BaseRefNode?,
    ): Pull {
        val pull = pullRequest.toPull(ref, CheckSummary.of(checks))
        val facts = toMergeFacts(checks, base, pull.stack?.downstack.orEmpty())
        val isMergeable = pull.state == PullState.Open && canMerge
        return pull.copy(
            merge = if (isMergeable) mergeStatus(pull, this, facts) else null,
            isBaseFrozen = facts.isBaseFrozen && pull.isOpen && pull.mergeBase == pull.base,
            canSetReviewers = canTriage && pull.isOpen,
            // GitHub は、PR の Milestone を変えられるかを返さない
            attributes = pull.attributes.copy(canSetMilestone = canTriage),
            controls = pull.controls.copy(canLock = canMerge),
            canRevert = canMerge && pull.state == PullState.Merged,
            canSetBase = pull.canUpdate && pull.isOpen,
            canSetClosingIssues = canMerge,
        )
    }

    /** [Pull.mergeBase] に掛かる条件 */
    private suspend fun PullNode.readMergeBase(ref: PullRequestRef): BaseRefNode? {
        val branch = toStack()?.base ?: baseRefName
        return if (branch == baseRefName) baseRef else gitHub.readBase(ref, branch)
    }

    private suspend fun closingIssues(pull: PullNode): List<RelatedIssue> {
        val issues = pull.closingIssuesReferences?.firstPage().orEmpty()
        if (issues.isEmpty()) return emptyList()
        val statuses = gitHub.issueStatuses(issues.map { it.id })
        return issues
            .map { it.toRelated(statuses::get, pull.manuallyLinkedIssues) }
            .also { gitHub.titles.remember(it) }
    }

    private suspend fun mergeStatus(
        pull: Pull,
        repository: RepositoryNode,
        facts: MergeFacts,
    ): MergeStatus {
        val holds = facts.holds()
        return MergeStatus(
            blockers = holds.map { it.blocker },
            // stack では、一番下の PR だけが、ルールを bypass してマージできる
            canBypass =
                pull.stack?.downstack.isNullOrEmpty() &&
                    gitHub.canBypass(pull.ref, holds, repository.pullRequest.viewerCanMergeAsAdmin),
            method = facts.method,
            methods = facts.methods,
            autoMerge = repository.autoMerge,
        )
    }

    private companion object {
        const val PULL_QUERY = $$"""
            query($owner: String!, $repo: String!, $number: Int!) {
              repository(owner: $owner, name: $repo) {
                viewerPermission viewerDefaultMergeMethod
                mergeCommitAllowed squashMergeAllowed rebaseMergeAllowed autoMergeAllowed
                pullRequest(number: $number) {
                  mergeStateStatus isInMergeQueue isMergeQueueEnabled viewerCanMergeAsAdmin
                  viewerCanEnableAutoMerge viewerCanDisableAutoMerge autoMergeRequest { mergeMethod }
                  stackAutoMergeRequest: autoMergeRequest(includeStack: true) { mergeMethod }
                  $${StackNode.FIELDS}
                  approvals: latestOpinionatedReviews(first: 100, writersOnly: true) {
                    $${Nodes.PAGE_INFO} nodes { state }
                  }
                  baseRef { $${BaseRefNode.FIELDS} }
                  id title bodyHTML state isDraft createdAt additions deletions changedFiles
                  headRef { id } headRepository { id viewerPermission } viewerCanUpdateBranch viewerCanDeleteHeadRef
                  headRefName headRefOid baseRefName reviewDecision viewerCanUpdate viewerDidAuthor
                  $${ReactionGroupNode.FIELDS}
                  author { $${ActorNode.FIELDS} }
                  $${Reviewer.FIELDS}
                  pendingReviews: reviews(states: PENDING) { totalCount }
                  $${ReviewThreadNode.FIELDS}
                  $${Attributes.FIELDS}
                  $${ItemControls.FIELDS}
                  closingIssuesReferences(first: 100) {
                    $${Nodes.PAGE_INFO} nodes { $${RelatedIssueNode.FIELDS} }
                  }
                  manuallyLinkedIssues: closingIssuesReferences(first: 100, userLinkedOnly: true) {
                    $${Nodes.PAGE_INFO} nodes { id }
                  }
                  commits { totalCount }
                }
              }
            }
        """

        /** GitHub がチェックを集めるのに時間をかけるため、[PULL_QUERY] に含めず、並べて送る */
        const val CHECKS_QUERY = $$"""
            query($owner: String!, $repo: String!, $number: Int!) {
              repository(owner: $owner, name: $repo) {
                pullRequest(number: $number) {
                  id lastCommit: commits(last: 1) { $${CommitNode.FIELDS_WITH_REQUIRED} }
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
private class CheckedData(
    val repository: CheckedRepository,
)

@Serializable
private class CheckedRepository(
    val pullRequest: CheckedPull,
)

@Serializable
private class CheckedPull(
    val id: String,
    val lastCommit: Last<CommitNode>,
)

@Serializable
private class RepositoryNode(
    private val viewerPermission: String? = null,
    private val viewerDefaultMergeMethod: String,
    private val mergeCommitAllowed: Boolean,
    private val squashMergeAllowed: Boolean,
    private val rebaseMergeAllowed: Boolean,
    private val autoMergeAllowed: Boolean,
    val pullRequest: PullNode,
) {
    val canMerge: Boolean get() = viewerPermission in WRITERS
    val canTriage: Boolean get() = canMerge || viewerPermission == "TRIAGE"

    val autoMerge: AutoMerge?
        get() {
            val request = pullRequest.autoMergeRequest
            return when {
                request != null -> {
                    AutoMerge(true, pullRequest.viewerCanDisableAutoMerge, MergeMethod.of(request.mergeMethod))
                }

                // stack の上にある PR からの予約は、この PR からは取り消せない
                pullRequest.stackAutoMergeRequest != null -> {
                    AutoMerge(true, canChange = false, MergeMethod.of(pullRequest.stackAutoMergeRequest.mergeMethod))
                }

                // 下にある PR もまとめて予約することになるが、そのことを見せる所が無い
                pullRequest.toStack()?.downstack?.isNotEmpty() == true -> {
                    null
                }

                // すぐにマージできる PR には、GitHub が予約を受け付けない
                autoMergeAllowed && pullRequest.viewerCanEnableAutoMerge -> {
                    AutoMerge(false)
                }

                else -> {
                    null
                }
            }
        }

    /** [base] は、ルールを決めるブランチである */
    fun toMergeFacts(
        checks: List<CheckNode>,
        base: BaseRefNode?,
        downstack: List<StackedPull>,
    ) = MergeFacts(
        state = pullRequest.mergeStateStatus,
        isInQueue = pullRequest.isInMergeQueue,
        reviews =
            MergeFacts.Reviews(
                decision = pullRequest.reviewDecision,
                approvals = pullRequest.approvals?.count { it.state == "APPROVED" }?.value ?: 0,
                unresolvedThreads = ReviewThreadNode.countUnresolved(pullRequest.reviewThreads),
            ),
        checks = checks,
        guards = base?.guards(isAdmin = viewerPermission == "ADMIN").orEmpty(),
        methods =
            MergeFacts.Methods(
                allowed =
                    setOfNotNull(
                        MergeMethod.Merge.takeIf { mergeCommitAllowed },
                        MergeMethod.Squash.takeIf { squashMergeAllowed },
                        MergeMethod.Rebase.takeIf { rebaseMergeAllowed },
                    ),
                preferred = MergeMethod.of(viewerDefaultMergeMethod) ?: MergeMethod.Merge,
                isDecidedByQueue = pullRequest.isMergeQueueEnabled,
            ),
        downstack = downstack,
    )
}

@Serializable
private class PullNode(
    val mergeStateStatus: String,
    val isInMergeQueue: Boolean,
    val isMergeQueueEnabled: Boolean,
    val viewerCanMergeAsAdmin: Boolean,
    val viewerCanEnableAutoMerge: Boolean,
    val viewerCanDisableAutoMerge: Boolean,
    val autoMergeRequest: AutoMergeNode? = null,
    /** stack の、上にある PR からの予約も含む */
    val stackAutoMergeRequest: AutoMergeNode? = null,
    private val stack: StackNode? = null,
    private val stackEntry: StackNode.PositionNode? = null,
    val approvals: Nodes<ReviewNode>? = null,
    val baseRef: BaseRefNode? = null,
    val id: String,
    val title: String,
    @SerialName("bodyHTML") val body: MarkdownHtml,
    val state: String,
    val isDraft: Boolean,
    val createdAt: Instant,
    val additions: Int,
    val deletions: Int,
    val changedFiles: Int,
    private val headRef: HeadRefNode? = null,
    private val headRepository: HeadRepositoryNode? = null,
    private val viewerCanUpdateBranch: Boolean,
    private val viewerCanDeleteHeadRef: Boolean,
    val headRefName: String,
    val headRefOid: String,
    val baseRefName: String,
    val reviewDecision: String? = null,
    val viewerCanUpdate: Boolean,
    val viewerCanAssign: Boolean,
    val viewerCanLabel: Boolean,
    val viewerDidAuthor: Boolean,
    val viewerCanReact: Boolean,
    val reactionGroups: List<ReactionGroupNode>? = null,
    val author: ActorNode? = null,
    val reviewRequests: Nodes<ReviewRequestNode>? = null,
    val latestOpinionatedReviews: Nodes<ReviewNode>? = null,
    val latestReviews: Nodes<ReviewNode>? = null,
    /** GitHub は、送る前のレビューを、書いた本人にだけ返す */
    val pendingReviews: Count,
    val reviewThreads: Nodes<ReviewThreadNode>,
    val assignedActors: Nodes<ActorNode>? = null,
    val labels: Nodes<LabelNode>? = null,
    val milestone: MilestoneNode? = null,
    val closingIssuesReferences: Nodes<RelatedIssueNode>? = null,
    val manuallyLinkedIssues: Nodes<LinkedNode>? = null,
    val viewerCanSubscribe: Boolean,
    val viewerSubscription: String? = null,
    val locked: Boolean,
    val activeLockReason: String? = null,
    val commits: Count,
) {
    fun toStack(): PullStack? = stackEntry?.let { stack?.toStack(it.position) }

    /** 開いている PR のブランチを消すと、GitHub が PR を閉じる。そのため、消すのは終わった PR だけにする */
    private fun headBranch(isOpen: Boolean) =
        HeadBranch(
            id = headRef?.id,
            repositoryId = headRepository?.id,
            canUpdate = isOpen && viewerCanUpdateBranch,
            canDelete = !isOpen && headRef != null && viewerCanDeleteHeadRef,
            canRestore = !isOpen && headRef == null && headRepository?.canWrite == true,
        )

    fun toPull(
        ref: PullRequestRef,
        checks: CheckSummary,
    ) = Pull(
        id = id,
        ref = ref,
        title = title,
        body = body,
        reactions = ReactionGroupNode.toReactions(id, viewerCanReact, reactionGroups),
        state = PullState.of(state, isDraft),
        author = author?.toActor() ?: Actor.Ghost,
        createdAt = createdAt,
        head = headRefName,
        base = baseRefName,
        headBranch = headBranch(isOpen = state == "OPEN"),
        additions = additions,
        deletions = deletions,
        changedFiles = changedFiles,
        checks = checks,
        reviewers =
            Reviewer.of(
                reviewRequests,
                latestOpinionatedReviews,
                latestReviews,
                author?.toActor() ?: Actor.Ghost,
            ),
        isReviewSatisfied = reviewDecision?.let { it == "APPROVED" },
        unresolvedThreads = ReviewThreadNode.countUnresolved(reviewThreads),
        commits = commits.totalCount,
        attributes =
            Attributes(
                assignees = assignedActors.toAssignees(),
                canSetAssignees = viewerCanAssign,
                labels = LabelNode.toLabels(labels),
                canSetLabels = viewerCanLabel,
                milestone = milestone?.toMilestone(),
            ),
        controls =
            ItemControls(
                isSubscribed = viewerSubscription == ItemControlApi.SUBSCRIBED,
                canSubscribe = viewerCanSubscribe,
                isLocked = locked,
                lockReason = LockReason.of(activeLockReason),
            ),
        canUpdate = viewerCanUpdate,
        isMine = viewerDidAuthor,
        hasPendingReview = pendingReviews.totalCount > 0,
        headCommit = headRefOid,
        stack = toStack(),
    )
}

@Serializable
private class AutoMergeNode(
    val mergeMethod: String,
)

@Serializable
private class Count(
    val totalCount: Int,
)
