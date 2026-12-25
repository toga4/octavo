package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.toggleTask
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.IssueStatusNode
import dev.clomie.octavo.core.label.LabelNode
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.post.PostNode
import dev.clomie.octavo.core.post.SourceApi
import dev.clomie.octavo.core.post.addComment
import dev.clomie.octavo.core.reaction.ReactionGroupNode
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.setReaction
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlin.time.Instant

class IssueApi(
    private val gitHub: GitHubClient,
) {
    val sources = SourceApi(gitHub)

    suspend fun load(ref: IssueRef): Issue =
        coroutineScope {
            val statuses = async { loadStatuses(ref) }
            val response = gitHub.graphql<IssueData>(ISSUE_QUERY) { put(ref) }
            val node = response.readable.repository.issue
            val comments =
                node.comments.all { after ->
                    gitHub
                        .graphql<NextCommentsData>(NEXT_COMMENTS_QUERY) {
                            put("id", node.id)
                            put("after", after)
                        }.complete()
                        .node.comments
                }
            node.toIssue(ref, comments, statuses.await(), response.error)
        }

    /** 細かい状態。public preview の API なので、読めなければ null を返し、開いているか閉じているかだけで見せる */
    private suspend fun loadStatuses(ref: IssueRef): StatusRepositoryNode? =
        try {
            gitHub.graphql<StatusData>(STATUS_QUERY) { put(ref) }.readable.repository
        } catch (_: GitHubException.Refused) {
            null
        } catch (_: GitHubException.Unreadable) {
            null
        }

    /** 状態を変える。閉じた状態にすると Issue が閉じ、開いた状態にすると開き直る */
    suspend fun setStatus(
        issue: Issue,
        status: IssueStatus,
    ) = when {
        status.id != null -> {
            gitHub.mutate("setIssueStatus") {
                put("issueId", issue.id)
                put("statusId", status.id)
            }
        }

        status.isClosed -> {
            gitHub.mutate("closeIssue") {
                put("issueId", issue.id)
                put("stateReason", if (status.stage == IssueStatus.Stage.Completed) "COMPLETED" else "NOT_PLANNED")
            }
        }

        else -> {
            gitHub.mutate("reopenIssue") { put("issueId", issue.id) }
        }
    }

    suspend fun send(
        issue: Issue,
        text: String,
    ) = gitHub.addComment(issue.id, text)

    suspend fun setReaction(
        subjectId: String,
        kind: ReactionKind,
        isOn: Boolean,
    ) = gitHub.setReaction(subjectId, kind, isOn)

    /** [body] の、画面に見せていた [shown] の [index] 番目のチェックボックスを切り替える */
    suspend fun toggleTask(
        body: EditableBody,
        shown: List<MarkdownTask>,
        index: Int,
    ) = gitHub.toggleTask(body, shown, index)

    private fun JsonObjectBuilder.put(ref: IssueRef) {
        put("owner", ref.owner)
        put("repo", ref.repo)
        put("number", ref.number)
    }

    private companion object {
        const val ISSUE_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                issue(number: ${'$'}number) {
                  ${RelatedIssueNode.FIELDS}
                  bodyHTML createdAt viewerCanUpdate viewerCanClose viewerCanReopen viewerCanAssign viewerCanLabel
                  ${ReactionGroupNode.FIELDS}
                  author { ${ActorNode.FIELDS} }
                  assignedActors(first: 100) { ${Nodes.PAGE_INFO} nodes { ${ActorNode.PERSON_FIELDS} } }
                  ${LabelNode.FIELDS}
                  parent { ${RelatedIssueNode.FIELDS} }
                  subIssues(first: 100) { ${Nodes.PAGE_INFO} nodes { ${RelatedIssueNode.FIELDS} } }
                  closedByPullRequestsReferences(first: 100, includeClosedPrs: true) {
                    ${Nodes.PAGE_INFO} nodes { ${RelatedPullNode.FIELDS} }
                  }
                  comments(first: 100) { ${Nodes.PAGE_INFO} nodes { ${PostNode.FIELDS} } }
                }
              }
            }
        """

        const val NEXT_COMMENTS_QUERY = """
            query(${'$'}id: ID!, ${'$'}after: String) {
              node(id: ${'$'}id) {
                ... on Issue {
                  comments(first: 100, after: ${'$'}after) { ${Nodes.PAGE_INFO} nodes { ${PostNode.FIELDS} } }
                }
              }
            }
        """

        const val STATUS_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                planningStatuses(first: 100) { ${Nodes.PAGE_INFO} nodes { ${IssueStatusNode.FIELDS} } }
                issue(number: ${'$'}number) {
                  viewerCanSetStatus
                  ${IssueWithStatusNode.FIELDS}
                  parent { ${IssueWithStatusNode.FIELDS} }
                  subIssues(first: 100) { ${Nodes.PAGE_INFO} nodes { ${IssueWithStatusNode.FIELDS} } }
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
    val issue: IssueNode,
)

@Serializable
private class NextCommentsData(
    val node: CommentsNode,
)

@Serializable
private class CommentsNode(
    val comments: Nodes<PostNode>,
)

@Serializable
private class IssueNode(
    val id: String,
    val title: String,
    val state: String,
    val stateReason: String? = null,
    val bodyHTML: String,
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
    val parent: RelatedIssueNode? = null,
    val subIssues: Nodes<RelatedIssueNode>? = null,
    val closedByPullRequestsReferences: Nodes<RelatedPullNode>? = null,
    val comments: Nodes<PostNode>,
) {
    fun toIssue(
        ref: IssueRef,
        comments: List<PostNode>,
        statuses: StatusRepositoryNode?,
        error: String?,
    ): Issue {
        val status = statuses?.statusOf(id) ?: IssueStatus.of(state, stateReason)
        return Issue(
            id = id,
            ref = ref,
            title = title,
            body =
                Post(
                    author = author?.toActor() ?: Actor.Ghost,
                    createdAt = createdAt,
                    body = readMarkdown(bodyHTML),
                    reactions = ReactionGroupNode.toReactions(id, viewerCanReact, reactionGroups),
                    editableBody = if (viewerCanUpdate) EditableBody(EditableBody.Kind.Issue, id) else null,
                ),
            status = status,
            statusChoices = statuses?.choices()?.ifEmpty { null } ?: basicChoices(status),
            // 担当者は 10 人、sub-issue は 100 件までしか付けられない。PR も、100 件を超えれば並べても読めない
            assignees = assignedActors?.firstPage().orEmpty().map { it.toAssignee() },
            canSetAssignees = viewerCanAssign,
            labels = LabelNode.toLabels(labels),
            canSetLabels = viewerCanLabel,
            parent = parent?.toRelated(statuses),
            pulls = closedByPullRequestsReferences?.firstPage().orEmpty().map { it.toRelated() },
            subIssues = subIssues?.firstPage().orEmpty().map { it.toRelated(statuses) },
            comments =
                comments
                    .filter { !it.isMinimized }
                    .map { it.toPost(EditableBody.Kind.Comment) }
                    .sortedByDescending { it.createdAt },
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
private class RelatedIssueNode(
    val id: String,
    val number: Int,
    val title: String,
    val state: String,
    val stateReason: String? = null,
    val repository: RepositoryNameNode,
) {
    fun toRelated(statuses: StatusRepositoryNode?) =
        RelatedIssue(
            ref = IssueRef(repository.owner.login, repository.name, number),
            title = title,
            status = statuses?.statusOf(id) ?: IssueStatus.of(state, stateReason),
        )

    companion object {
        const val FIELDS =
            "id number title state stateReason(enableDuplicate: true) ${RepositoryNameNode.FIELDS}"
    }
}

@Serializable
private class RelatedPullNode(
    val number: Int,
    val title: String,
    val state: String,
    val isDraft: Boolean,
    val repository: RepositoryNameNode,
) {
    fun toRelated() =
        RelatedPull(
            ref = PullRequestRef(repository.owner.login, repository.name, number),
            title = title,
            state = PullState.of(state, isDraft),
        )

    companion object {
        const val FIELDS = "number title state isDraft ${RepositoryNameNode.FIELDS}"
    }
}

@Serializable
private class RepositoryNameNode(
    val name: String,
    val owner: OwnerNode,
) {
    companion object {
        const val FIELDS = "repository { name owner { login } }"
    }
}

@Serializable
private class OwnerNode(
    val login: String,
)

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

    /** この Issue・親・sub-issue のうち、[id] の状態。GitHub が状態を付けていなければ null */
    fun statusOf(id: String): IssueStatus? =
        (listOfNotNull(issue.own, issue.parent) + issue.subIssues?.firstPage().orEmpty())
            .find { it.id == id }
            ?.status
            ?.toStatus(all)

    fun choices(): List<IssueStatus> =
        if (issue.viewerCanSetStatus) all.filter { !it.isDuplicate }.map { it.toStatus(all) } else emptyList()
}

@Serializable
private class StatusIssueNode(
    val viewerCanSetStatus: Boolean = false,
    private val id: String,
    private val status: IssueStatusNode? = null,
    val parent: IssueWithStatusNode? = null,
    val subIssues: Nodes<IssueWithStatusNode>? = null,
) {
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
