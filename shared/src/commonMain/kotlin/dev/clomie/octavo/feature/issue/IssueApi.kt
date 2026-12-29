package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.artifact.ItemArtifactApi
import dev.clomie.octavo.core.attribute.Attributes
import dev.clomie.octavo.core.attribute.IssueTypeNode
import dev.clomie.octavo.core.attribute.MilestoneNode
import dev.clomie.octavo.core.attribute.toAssignees
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.WRITERS
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.IssueStatusNode
import dev.clomie.octavo.core.item.ItemControlApi
import dev.clomie.octavo.core.item.ItemControls
import dev.clomie.octavo.core.item.LockReason
import dev.clomie.octavo.core.label.LabelNode
import dev.clomie.octavo.core.markdown.MarkdownHtml
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.SourceApi
import dev.clomie.octavo.core.post.addComment
import dev.clomie.octavo.core.project.ProjectItemApi
import dev.clomie.octavo.core.reaction.ReactionGroupNode
import dev.clomie.octavo.core.relation.LinkedNode
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedIssueNode
import dev.clomie.octavo.core.relation.RelatedPullNode
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlin.time.Instant

class IssueApi(
    private val gitHub: GitHubClient,
) {
    val sources = SourceApi(gitHub)
    val fields = IssueFieldApi(gitHub)
    private val projects = ProjectItemApi(gitHub)
    private val artifacts = ItemArtifactApi(gitHub)

    suspend fun load(ref: IssueRef): Issue =
        coroutineScope {
            val statuses = async { loadStatuses(ref) }
            val shownFields = async { fields.load(ref) }
            val shownProjects = async { projects.load(ref) }
            val shownArtifacts = async { artifacts.list(ref) }
            val response = gitHub.graphql<IssueData>(ISSUE_QUERY) { put(ref) }
            val repository = response.readable.repository
            val issue = repository.issue.toIssue(ref, statuses.await(), response.error)
            // GitHub は、つながる PR・ロック・固定・場所を変えられるかを返さない
            gitHub.titles.remember(ref.url, issue.title)
            gitHub.titles.remember(issue.relatedItems)
            issue.copy(
                fields = shownFields.await(),
                projects = shownProjects.await(),
                artifacts = shownArtifacts.await(),
                canSetPulls = repository.canWrite,
                canTransfer = repository.canWrite,
                controls = issue.controls.copy(canLock = repository.canWrite, canPin = repository.canWrite),
            )
        }

    /** 一覧などで読んだ、[ref] の題名 */
    fun knownTitle(ref: IssueRef): String? = gitHub.titles[ref.url]

    /** 細かい状態。public preview の API なので、読めなければ null を返し、開いているか閉じているかだけで見せる */
    private suspend fun loadStatuses(ref: IssueRef): StatusRepositoryNode? =
        try {
            gitHub.graphql<StatusData>(STATUS_QUERY) { put(ref) }.readable.repository
        } catch (_: GitHubException.Refused) {
            null
        } catch (_: GitHubException.Unreadable) {
            null
        }

    /** 状態を変える。閉じた状態にすると Issue が閉じ、開いた状態にすると開き直る。Duplicate にするには [original] が要る */
    suspend fun setStatus(
        issue: Issue,
        status: IssueStatus,
        original: RelatedIssue? = null,
    ) = when {
        status.id != null -> {
            gitHub.mutate("setIssueStatus") {
                put("issueId", issue.id)
                put("statusId", status.id)
                original?.let { put("duplicateIssueId", it.id) }
            }
        }

        status.isClosed -> {
            gitHub.mutate("closeIssue") {
                put("issueId", issue.id)
                put("stateReason", reasonToClose(status))
                original?.let { put("duplicateIssueId", it.id) }
            }
        }

        else -> {
            gitHub.mutate("reopenIssue") { put("issueId", issue.id) }
        }
    }

    private fun reasonToClose(status: IssueStatus) =
        when (status.stage) {
            IssueStatus.Stage.Completed -> "COMPLETED"
            IssueStatus.Stage.Duplicate -> "DUPLICATE"
            else -> "NOT_PLANNED"
        }

    suspend fun send(
        issue: Issue,
        text: String,
    ) = gitHub.addComment(issue.id, text)

    private fun JsonObjectBuilder.put(ref: IssueRef) {
        put("owner", ref.owner)
        put("repo", ref.repo)
        put("number", ref.number)
    }

    private companion object {
        const val ISSUE_QUERY = $$"""
            query($owner: String!, $repo: String!, $number: Int!) {
              repository(owner: $owner, name: $repo) {
                viewerPermission
                issue(number: $number) {
                  $${RelatedIssueNode.FIELDS}
                  viewerCanUpdateMetadata viewerCanDelete
                  bodyHTML createdAt viewerCanUpdate viewerCanClose viewerCanReopen
                  $${ReactionGroupNode.FIELDS}
                  author { $${ActorNode.FIELDS} }
                  $${Attributes.FIELDS} $${Attributes.ISSUE_FIELDS}
                  $${ItemControls.FIELDS} isPinned
                  parent { $${RelatedIssueNode.FIELDS} }
                  duplicateOf { $${RelatedIssueNode.FIELDS} }
                  blockedBy(first: 100) { $${Nodes.PAGE_INFO} nodes { $${RelatedIssueNode.FIELDS} } }
                  blocking(first: 100) { $${Nodes.PAGE_INFO} nodes { $${RelatedIssueNode.FIELDS} } }
                  subIssues(first: 100) { $${Nodes.PAGE_INFO} nodes { $${RelatedIssueNode.FIELDS} } }
                  closedByPullRequestsReferences(first: 100, includeClosedPrs: true) {
                    $${Nodes.PAGE_INFO} nodes { $${RelatedPullNode.FIELDS} }
                  }
                  manuallyLinkedPulls: closedByPullRequestsReferences(
                    first: 100, includeClosedPrs: true, userLinkedOnly: true
                  ) { $${Nodes.PAGE_INFO} nodes { id } }
                }
              }
            }
        """

        const val STATUS_QUERY = $$"""
            query($owner: String!, $repo: String!, $number: Int!) {
              repository(owner: $owner, name: $repo) {
                planningStatuses(first: 100) { $${Nodes.PAGE_INFO} nodes { $${IssueStatusNode.FIELDS} } }
                issue(number: $number) {
                  viewerCanSetStatus
                  $${IssueWithStatusNode.FIELDS}
                  parent { $${IssueWithStatusNode.FIELDS} }
                  duplicateOf { $${IssueWithStatusNode.FIELDS} }
                  blockedBy(first: 100) { $${Nodes.PAGE_INFO} nodes { $${IssueWithStatusNode.FIELDS} } }
                  blocking(first: 100) { $${Nodes.PAGE_INFO} nodes { $${IssueWithStatusNode.FIELDS} } }
                  subIssues(first: 100) { $${Nodes.PAGE_INFO} nodes { $${IssueWithStatusNode.FIELDS} } }
                }
              }
            }
        """
    }
}

@Serializable
private class IssueData(
    val repository: RepositoryNode,
)

@Serializable
private class RepositoryNode(
    private val viewerPermission: String? = null,
    val issue: IssueNode,
) {
    val canWrite: Boolean get() = viewerPermission in WRITERS
}

@Serializable
private class IssueNode(
    val id: String,
    val title: String,
    val state: String,
    val stateReason: String? = null,
    @SerialName("bodyHTML") val body: MarkdownHtml,
    val createdAt: Instant,
    val viewerCanUpdate: Boolean,
    val viewerCanClose: Boolean,
    val viewerCanReopen: Boolean,
    val viewerCanAssign: Boolean,
    val viewerCanLabel: Boolean,
    val viewerCanReact: Boolean,
    val reactionGroups: List<ReactionGroupNode>? = null,
    val author: ActorNode? = null,
    val assignedActors: Nodes<ActorNode>? = null,
    val labels: Nodes<LabelNode>? = null,
    val milestone: MilestoneNode? = null,
    val viewerCanSetMilestone: Boolean,
    val issueType: IssueTypeNode? = null,
    val viewerCanType: Boolean? = null,
    val parent: RelatedIssueNode? = null,
    val duplicateOf: RelatedIssueNode? = null,
    val blockedBy: Nodes<RelatedIssueNode>,
    val blocking: Nodes<RelatedIssueNode>,
    val subIssues: Nodes<RelatedIssueNode>? = null,
    val closedByPullRequestsReferences: Nodes<RelatedPullNode>? = null,
    val manuallyLinkedPulls: Nodes<LinkedNode>? = null,
    val viewerCanUpdateMetadata: Boolean? = null,
    val viewerCanDelete: Boolean,
    val viewerCanSubscribe: Boolean,
    val viewerSubscription: String? = null,
    val locked: Boolean,
    val activeLockReason: String? = null,
    val isPinned: Boolean? = null,
) {
    fun toIssue(
        ref: IssueRef,
        statuses: StatusRepositoryNode?,
        error: String?,
    ): Issue {
        val statusOf = { id: String -> statuses?.statusOf(id) }
        val status = statusOf(id) ?: IssueStatus.of(state, stateReason)
        return Issue(
            id = id,
            ref = ref,
            title = title,
            body =
                Post(
                    author = author?.toActor() ?: Actor.Ghost,
                    createdAt = createdAt,
                    body = body,
                    reactions = ReactionGroupNode.toReactions(id, viewerCanReact, reactionGroups),
                    editableBody = if (viewerCanUpdate) EditableBody(EditableBody.Kind.Issue, id) else null,
                ),
            status = status,
            statusChoices = statuses?.choices()?.ifEmpty { null } ?: basicChoices(status),
            duplicateOf = duplicateOf?.toRelated(statusOf),
            attributes =
                Attributes(
                    assignees = assignedActors.toAssignees(),
                    canSetAssignees = viewerCanAssign,
                    labels = LabelNode.toLabels(labels),
                    canSetLabels = viewerCanLabel,
                    milestone = milestone?.toMilestone(),
                    canSetMilestone = viewerCanSetMilestone,
                    type = issueType?.toIssueType(),
                    canSetType = viewerCanType == true,
                ),
            parent = parent?.toRelated(statusOf),
            // ブロックの関係は 50 件まで、sub-issue は 100 件までしか付けられない。PR は、100 件を超えれば並べても読めない
            blockedBy = blockedBy.firstPage().map { it.toRelated(statusOf) },
            blocking = blocking.firstPage().map { it.toRelated(statusOf) },
            pulls = closedByPullRequestsReferences?.firstPage().orEmpty().map { it.toRelated(manuallyLinkedPulls) },
            subIssues = subIssues?.firstPage().orEmpty().map { it.toRelated(statusOf) },
            canSetRelations = viewerCanUpdateMetadata == true,
            canDelete = viewerCanDelete,
            controls =
                ItemControls(
                    isSubscribed = viewerSubscription == ItemControlApi.SUBSCRIBED,
                    canSubscribe = viewerCanSubscribe,
                    isLocked = locked,
                    lockReason = LockReason.of(activeLockReason),
                    isPinned = isPinned == true,
                ),
            error = error,
        )
    }

    /** 状態を選ぶ権限が無くても、自分が作った Issue は、閉じたり開き直したりできる */
    private fun basicChoices(status: IssueStatus): List<IssueStatus> {
        val canChange = if (status.isClosed) viewerCanReopen else viewerCanClose
        return if (canChange) IssueStatus.Basic.filter { it.isClosed != status.isClosed } else emptyList()
    }
}

@Serializable
private class StatusData(
    val repository: StatusRepositoryNode,
)

@Serializable
private class StatusRepositoryNode(
    private val planningStatuses: Nodes<IssueStatusNode>? = null,
    private val issue: StatusIssueNode,
) {
    private val all get() = planningStatuses?.firstPage().orEmpty()

    /** この Issue・親・元の Issue・ブロックの関係の Issue・sub-issue のうち、[id] の状態。GitHub が状態を付けていなければ null */
    fun statusOf(id: String): IssueStatus? =
        (listOfNotNull(issue.own, issue.parent, issue.duplicateOf) + issue.listed)
            .find { it.id == id }
            ?.status
            ?.toStatus(all)

    fun choices(): List<IssueStatus> = if (issue.viewerCanSetStatus) all.map { it.toStatus(all) } else emptyList()
}

@Serializable
private class StatusIssueNode(
    val viewerCanSetStatus: Boolean = false,
    private val id: String,
    private val status: IssueStatusNode? = null,
    val parent: IssueWithStatusNode? = null,
    val duplicateOf: IssueWithStatusNode? = null,
    private val blockedBy: Nodes<IssueWithStatusNode>? = null,
    private val blocking: Nodes<IssueWithStatusNode>? = null,
    private val subIssues: Nodes<IssueWithStatusNode>? = null,
) {
    val listed get() = listOfNotNull(blockedBy, blocking, subIssues).flatMap { it.firstPage() }
    val own: IssueWithStatusNode get() = IssueWithStatusNode(id, status)
}

@Serializable
private class IssueWithStatusNode(
    val id: String,
    val status: IssueStatusNode? = null,
) {
    companion object {
        const val FIELDS = "id status { ${IssueStatusNode.FIELDS} }"
    }
}
