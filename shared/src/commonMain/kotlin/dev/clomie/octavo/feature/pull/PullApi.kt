package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.artifact.ItemArtifact
import dev.clomie.octavo.core.artifact.ItemArtifactApi
import dev.clomie.octavo.core.attribute.Attributes
import dev.clomie.octavo.core.attribute.MilestoneNode
import dev.clomie.octavo.core.attribute.toAssignees
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.CheckNode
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
import dev.clomie.octavo.core.github.WRITERS
import dev.clomie.octavo.core.github.allChecks
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.github.toggleTask
import dev.clomie.octavo.core.issue.issueStatuses
import dev.clomie.octavo.core.item.ItemControlApi
import dev.clomie.octavo.core.item.ItemControls
import dev.clomie.octavo.core.item.LockReason
import dev.clomie.octavo.core.label.LabelNode
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.MarkdownHtml
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.project.ItemProjects
import dev.clomie.octavo.core.project.ProjectItemApi
import dev.clomie.octavo.core.reaction.ReactionGroupNode
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.Reactions
import dev.clomie.octavo.core.reaction.setReaction
import dev.clomie.octavo.core.relation.LinkedNode
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedIssueNode
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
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
    val canSetBase: Boolean = false,
    val headBranch: HeadBranch,
    val additions: Int,
    val deletions: Int,
    val changedFiles: Int,
    val checks: CheckSummary,
    val reviewers: List<Reviewer>,
    /** レビューの承認が要らないときは null */
    val isReviewSatisfied: Boolean?,
    val unresolvedThreads: PartialCount,
    val commits: Int,
    val attributes: Attributes,
    val projects: ItemProjects = ItemProjects(),
    /** マージすると閉じる Issue */
    val closingIssues: List<RelatedIssue> = emptyList(),
    val artifacts: List<ItemArtifact> = emptyList(),
    val canSetClosingIssues: Boolean = false,
    val controls: ItemControls = ItemControls(),
    /** 変更を取り消す PR を作れる */
    val canRevert: Boolean = false,
    val canUpdate: Boolean,
    val canSetReviewers: Boolean = false,
    /** 自分が作った PR */
    val isMine: Boolean,
    /** 自分が書き始めて、まだ送っていないレビューがある */
    val hasPendingReview: Boolean = false,
    /** 先端のコミット */
    val headCommit: String,
    /** マージのボタンを見せないときは null。Open でない PR と、書き込み権限の無いリポジトリの PR には見せない */
    val merge: MergeStatus? = null,
    /** base のブランチの更新を、ルールが禁止している */
    val isBaseFrozen: Boolean = false,
    /** ほかの PR に重ねていなければ null */
    val stack: PullStack? = null,
    /** 読めない項目があったときの、GitHub の説明 */
    val error: String? = null,
) {
    /** マージも閉じてもいない */
    val isOpen: Boolean get() = state == PullState.Draft || state == PullState.Open

    /** マージの結果が入るブランチ。stack の上にある PR では、[base] ではなく、一番下の PR のマージ先になる */
    val mergeBase: String get() = stack?.base ?: base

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
    private val projects = ProjectItemApi(gitHub)
    private val artifacts = ItemArtifactApi(gitHub)

    suspend fun load(ref: PullRequestRef): Pull =
        coroutineScope {
            val shownProjects = async { projects.load(ref) }
            val shownArtifacts = async { artifacts.list(ref) }
            loadPull(ref)
                .copy(projects = shownProjects.await(), artifacts = shownArtifacts.await())
                .also { gitHub.titles.remember(ref.url, it.title) }
        }

    /** 一覧などで読んだ、[ref] の題名 */
    fun knownTitle(ref: PullRequestRef): String? = gitHub.titles[ref.url]

    private suspend fun loadPull(ref: PullRequestRef): Pull {
        val response =
            gitHub.graphql<PullData>(PULL_QUERY) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
            }
        val repository = response.readable.repository
        val node = repository.pullRequest
        val checks = node.lastCommit.allChecks(gitHub, node.id)
        val pull = node.toPull(ref, CheckSummary.of(checks))
        val base = if (pull.mergeBase == pull.base) node.baseRef else gitHub.readBase(ref, pull.mergeBase)
        val facts = repository.toMergeFacts(checks, base, pull.stack?.downstack.orEmpty())
        val canMerge = pull.state == PullState.Open && repository.canMerge
        return pull.copy(
            merge = if (canMerge) mergeStatus(pull, repository, facts) else null,
            isBaseFrozen = facts.isBaseFrozen && pull.isOpen && pull.mergeBase == pull.base,
            canSetReviewers = repository.canTriage && pull.isOpen,
            // GitHub は、PR の Milestone を変えられるかを返さない
            attributes = pull.attributes.copy(canSetMilestone = repository.canTriage),
            controls = pull.controls.copy(canLock = repository.canMerge),
            canRevert = repository.canMerge && pull.state == PullState.Merged,
            canSetBase = pull.canUpdate && pull.isOpen,
            closingIssues = closingIssues(node),
            canSetClosingIssues = repository.canMerge,
            error = response.errors.firstOrNull { it.field !in BaseRefNode.OPTIONAL_FIELDS }?.message,
        )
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

    /** [pull] をマージする。[bypassesRules] が false なら、利用者が bypass できるルールでも、GitHub がマージを止める */
    suspend fun merge(
        pull: Pull,
        method: MergeMethod?,
        bypassesRules: Boolean,
    ) = gitHub.merge(pull.ref, pull.headCommit, method, bypassesRules)

    /**
     * 条件がそろったときに GitHub が [pull] を [method] でマージするように、予約するか、予約を取り消す。
     *
     * 画面に見せていたコミットの後に push があれば、GitHub は予約を断る。
     */
    suspend fun setAutoMerge(
        pull: Pull,
        isOn: Boolean,
        method: MergeMethod?,
    ) = gitHub.mutate(if (isOn) "enablePullRequestAutoMerge" else "disablePullRequestAutoMerge") {
        put("pullRequestId", pull.id)
        if (isOn) {
            put("expectedHeadOid", pull.headCommit)
            if (method != null) put("mergeMethod", method.name.uppercase())
        }
    }

    suspend fun changeState(
        change: PullChange,
        pull: Pull,
    ) = gitHub.mutate(change.mutation) { put("pullRequestId", pull.id) }

    /** マージした [pull] の変更を取り消す PR を作る */
    suspend fun revert(pull: Pull): PullRequestRef {
        val created =
            gitHub.mutate<RevertNode>("revertPullRequest", "revertPullRequest { number }") {
                put("pullRequestId", pull.id)
            }
        return pull.ref.copy(number = created.revertPullRequest.number)
    }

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
                  lastCommit: commits(last: 1) { $${CommitNode.FIELDS_WITH_REQUIRED} }
                }
              }
            }
        """
    }
}

@Serializable
private class RevertNode(
    val revertPullRequest: NumberNode,
)

@Serializable
private class NumberNode(
    val number: Int,
)

@Serializable
private class PullData(
    val repository: RepositoryNode,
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
    val lastCommit: Last<CommitNode>,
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
