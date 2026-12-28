package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.RepositoryNameNode
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.label.LabelNode
import dev.clomie.octavo.core.post.PostNode
import dev.clomie.octavo.core.timeline.ActivityNode.CommitNode
import dev.clomie.octavo.core.timeline.ActivityNode.ItemNode

/**
 * GraphQL の出来事の種類。
 *
 * [fields] は、出来事の日時と起こした人のほかに読む項目で、[read] は、読んだ項目を [Change] に変える。
 * [read] は、別の PR と Issue を [Change.items] に入れない。細かい状態を読んだ後に、[ActivityNode.items] から足す。
 */
internal class ActivityType(
    val name: String,
    private val fields: String = "",
    private val common: String = "id createdAt actor { ${ActorNode.FIELDS} }",
    /** 見せない出来事では null を返す */
    val read: (ActivityNode) -> Change?,
) {
    constructor(name: String, kind: ActivityKind, fields: String = "") :
        this(name, fields, read = { Change(kind, it.before, it.value) })

    val selection: String get() = "... on $name { $common $fields }"

    /** 問い合わせで種類を選ぶときの名前。`HeadRefDeletedEvent` なら `HEAD_REF_DELETED_EVENT` */
    val filter: String get() = name.replace(WordStart, "_").uppercase()

    companion object {
        private val WordStart = Regex("(?<=[a-z0-9])(?=[A-Z])")

        /** コメントとレビュー */
        private const val WRITTEN = "id createdAt actor: author { ${ActorNode.FIELDS} }"
        private const val LABEL = "label { ${LabelNode.NODE_FIELDS} }"
        private const val ASSIGNEE =
            "person: assignee { ${ActorNode.PERSON_FIELDS} ... on Organization { login avatarUrl(size: 64) } }"
        private const val REVIEWER = "person: requestedReviewer { ${ActorNode.REVIEWER_FIELDS} }"
        private const val PUSH = "beforeCommit { oid } afterCommit { oid }"
        private const val CONNECTION = "source { ${ItemNode.FIELDS} } subject { ${ItemNode.FIELDS} }"
        private const val CLOSER =
            "closer { ... on Commit { ${CommitNode.FIELDS} } ... on PullRequest { ${ItemNode.PULL_FIELDS} } }"
        private const val DUPLICATE = "item: canonical { ${ItemNode.FIELDS} }"
        private const val FIELD =
            "field: issueField { " +
                "... on IssueFieldDate { name } ... on IssueFieldNumber { name } ... on IssueFieldText { name } " +
                "... on IssueFieldSingleSelect { name } ... on IssueFieldMultiSelect { name } }"

        /**
         * PR と Issue の両方に起きる出来事。
         *
         * 購読とメンションは、GitHub の Web も見せないため含めない。
         * Projects の出来事は、許可の無い項目が 1 つでもあると、GitHub が問い合わせ全体を断るため含めない。
         */
        val Shared =
            listOf(
                ActivityType("LabeledEvent", LABEL) { it.toLabels(ActivityKind.Labeled) },
                ActivityType("UnlabeledEvent", LABEL) { it.toLabels(ActivityKind.Unlabeled) },
                ActivityType("AssignedEvent", ASSIGNEE) { it.toPeople(ActivityKind.Assigned) },
                ActivityType("UnassignedEvent", ASSIGNEE) { it.toPeople(ActivityKind.Unassigned) },
                ActivityType("MilestonedEvent", ActivityKind.Milestoned, "value: milestoneTitle"),
                ActivityType("DemilestonedEvent", ActivityKind.Demilestoned, "value: milestoneTitle"),
                ActivityType("RenamedTitleEvent", ActivityKind.Renamed, "before: previousTitle value: currentTitle"),
                ActivityType("ReopenedEvent", ActivityKind.Reopened),
                ActivityType("CrossReferencedEvent", "url willCloseTarget source { ${ItemNode.FIELDS} }") {
                    Change(if (it.willCloseTarget) ActivityKind.ClosingReferenced else ActivityKind.Referenced)
                },
                ActivityType("ReferencedEvent", "relatedCommit: commit { ${CommitNode.FIELDS} }") { node ->
                    node.relatedCommit?.let {
                        Change(ActivityKind.CommitReferenced, value = it.messageHeadline, commit = it.toRelated())
                    }
                },
                ActivityType("ConnectedEvent", ActivityKind.Connected, CONNECTION),
                ActivityType("DisconnectedEvent", ActivityKind.Disconnected, CONNECTION),
                ActivityType("MarkedAsDuplicateEvent", ActivityKind.MarkedAsDuplicate, DUPLICATE),
                ActivityType("UnmarkedAsDuplicateEvent", ActivityKind.UnmarkedAsDuplicate, DUPLICATE),
                ActivityType("ParentIssueAddedEvent", ActivityKind.ParentAdded, issue("parent")),
                ActivityType("ParentIssueRemovedEvent", ActivityKind.ParentRemoved, issue("parent")),
                ActivityType("SubIssueAddedEvent", ActivityKind.SubIssueAdded, issue("subIssue")),
                ActivityType("SubIssueRemovedEvent", ActivityKind.SubIssueRemoved, issue("subIssue")),
                ActivityType("BlockedByAddedEvent", ActivityKind.BlockedByAdded, issue("blockingIssue")),
                ActivityType("BlockedByRemovedEvent", ActivityKind.BlockedByRemoved, issue("blockingIssue")),
                ActivityType("BlockingAddedEvent", ActivityKind.BlockingAdded, issue("blockedIssue")),
                ActivityType("BlockingRemovedEvent", ActivityKind.BlockingRemoved, issue("blockedIssue")),
                ActivityType("IssueTypeAddedEvent", "issueType { name }") { it.toType(ActivityKind.TypeAdded) },
                ActivityType("IssueTypeChangedEvent", "beforeType: prevIssueType { name } issueType { name }") {
                    it.toType(ActivityKind.TypeChanged)
                },
                ActivityType("IssueTypeRemovedEvent", "issueType { name }") { it.toType(ActivityKind.TypeRemoved) },
                ActivityType("IssueFieldAddedEvent", "$FIELD fieldValue: value") {
                    it.toField(ActivityKind.FieldAdded)
                },
                ActivityType("IssueFieldChangedEvent", "$FIELD beforeFieldValue: previousValue fieldValue: newValue") {
                    it.toField(ActivityKind.FieldChanged)
                },
                ActivityType("IssueFieldRemovedEvent", FIELD) { it.toField(ActivityKind.FieldRemoved) },
                ActivityType("LockedEvent", ActivityKind.Locked),
                ActivityType("UnlockedEvent", ActivityKind.Unlocked),
                ActivityType("PinnedEvent", ActivityKind.Pinned),
                ActivityType("UnpinnedEvent", ActivityKind.Unpinned),
                ActivityType("IssueCommentPinnedEvent", ActivityKind.CommentPinned),
                ActivityType("IssueCommentUnpinnedEvent", ActivityKind.CommentUnpinned),
                ActivityType("CommentDeletedEvent", "person: deletedCommentAuthor { ${ActorNode.FIELDS} }") {
                    it.toPeople(ActivityKind.CommentDeleted)
                },
                ActivityType("TransferredEvent", "fromRepository { ${RepositoryNameNode.FIELDS_OF_REPOSITORY} }") {
                    Change(ActivityKind.Transferred, value = it.fromRepository?.toRef()?.toString())
                },
                ActivityType("ConvertedToDiscussionEvent", ActivityKind.ConvertedToDiscussion),
            )

        /** Issue だけに起きる出来事 */
        val IssueOnly =
            listOf(
                ActivityType(
                    "ClosedEvent",
                    "closedAs: stateReason duplicateOf { ${ItemNode.FIELDS} } $CLOSER",
                    read = ActivityNode::toClosing,
                ),
            )

        /** PR だけに起きる出来事 */
        val PullOnly =
            listOf(
                ActivityType(
                    "PullRequestCommit",
                    common =
                        "id commit { oid messageHeadline committedDate " +
                            "author { name avatarUrl(size: 64) user { ${ActorNode.FIELDS} } } }",
                ) { node ->
                    node.commit?.let {
                        Change(ActivityKind.Commit, value = it.messageHeadline, commit = RelatedCommit(it.oid, null))
                    }
                },
                ActivityType("PullRequestReview", "url reviewState: state", WRITTEN, ActivityNode::toReview),
                ActivityType("ReviewRequestedEvent", REVIEWER) { it.toPeople(ActivityKind.ReviewRequested) },
                ActivityType("ReviewRequestRemovedEvent", REVIEWER) { it.toPeople(ActivityKind.ReviewRequestRemoved) },
                ActivityType("ReviewDismissedEvent", "review { author { ${ActorNode.FIELDS} } }") {
                    Change(ActivityKind.ReviewDismissed, people = listOfNotNull(it.review?.author?.toActor()))
                },
                ActivityType("HeadRefForcePushedEvent", PUSH) { it.toPush(ActivityKind.ForcePushed) },
                ActivityType("BaseRefForcePushedEvent", PUSH) { it.toPush(ActivityKind.BaseForcePushed) },
                ActivityType(
                    "BaseRefChangedEvent",
                    ActivityKind.BaseChanged,
                    "before: previousRefName value: currentRefName",
                ),
                ActivityType(
                    "AutomaticBaseChangeSucceededEvent",
                    ActivityKind.BaseChanged,
                    "before: oldBase value: newBase",
                ),
                ActivityType(
                    "AutomaticBaseChangeFailedEvent",
                    ActivityKind.BaseChangeFailed,
                    "before: oldBase value: newBase",
                ),
                ActivityType("HeadRefDeletedEvent", ActivityKind.BranchDeleted, "value: headRefName"),
                ActivityType("HeadRefRestoredEvent", ActivityKind.BranchRestored),
                ActivityType("BaseRefDeletedEvent", "base: baseRefName") {
                    Change(ActivityKind.BaseDeleted, value = it.base)
                },
                // GitHub は、マージせずに閉じた PR にも、Issue と同じ「完了」の理由を付ける
                ActivityType("ClosedEvent", CLOSER) {
                    Change(ActivityKind.PullClosed, commit = it.closer?.toCommit())
                },
                ActivityType("ConvertToDraftEvent", ActivityKind.Drafted),
                ActivityType("ReadyForReviewEvent", ActivityKind.Readied),
                ActivityType("MergedEvent", "value: mergeRefName relatedCommit: commit { ${CommitNode.FIELDS} }") {
                    Change(ActivityKind.Merged, value = it.value, commit = it.relatedCommit?.toRelated())
                },
                ActivityType("AutoMergeEnabledEvent", ActivityKind.AutoMergeEnabled),
                ActivityType("AutoSquashEnabledEvent", ActivityKind.AutoMergeEnabled),
                ActivityType("AutoRebaseEnabledEvent", ActivityKind.AutoMergeEnabled),
                ActivityType("AutoMergeDisabledEvent", ActivityKind.AutoMergeDisabled),
                ActivityType("AddedToMergeQueueEvent", ActivityKind.Queued),
                ActivityType("RemovedFromMergeQueueEvent", ActivityKind.Dequeued),
                ActivityType("AddedToStackEvent", ActivityKind.Stacked),
                ActivityType("RemovedFromStackEvent", ActivityKind.Unstacked),
                ActivityType("DeployedEvent", "deployment { environment }") {
                    Change(ActivityKind.Deployed, value = it.deployment?.environment)
                },
            )

        /** 出来事と並べて読むコメント。[ActivityNode.comment] から読むため、出来事にはしない */
        val Comment = ActivityType("IssueComment", common = PostNode.FIELDS, read = { null })

        /** 書いた文を読む、コメントとレビュー */
        val Written =
            listOf(
                ActivityType("IssueComment", "text: bodyText", WRITTEN) { null },
                ActivityType(
                    "PullRequestReview",
                    "reviewState: state text: bodyText " +
                        "remarks: comments(first: 1) { ${Nodes.PAGE_INFO} nodes { text: bodyText } }",
                    WRITTEN,
                    ActivityNode::toReview,
                ),
            )

        /** 起きると通知が届く出来事 */
        val Notifying =
            setOf(
                "AssignedEvent",
                "ReopenedEvent",
                "ClosedEvent",
                "MergedEvent",
                "ReadyForReviewEvent",
                "ReviewRequestedEvent",
                "PullRequestCommit",
                "HeadRefForcePushedEvent",
            )

        private fun issue(name: String) = "item: $name { ${ItemNode.ISSUE_FIELDS} }"
    }
}

private fun ActivityNode.toLabels(kind: ActivityKind) = Change(kind, labels = listOfNotNull(label?.toLabel()))

private fun ActivityNode.toPeople(kind: ActivityKind) = Change(kind, people = listOfNotNull(person?.toActor()))

private fun ActivityNode.toPush(kind: ActivityKind): Change {
    val before = beforeCommit?.oid
    val after = afterCommit?.oid
    val push =
        if (before == null || after == null) {
            null
        } else {
            RelatedPush(before, after, isBase = kind == ActivityKind.BaseForcePushed)
        }
    return Change(kind, before?.shortCommit(), after?.shortCommit(), push = push)
}

private fun ActivityNode.toType(kind: ActivityKind) = Change(kind, beforeType?.name, issueType?.name)

private fun ActivityNode.toField(kind: ActivityKind) =
    Change(kind, beforeFieldValue, listOfNotNull(field?.name, fieldValue).joinToString(": "))

private fun ActivityNode.toClosing(): Change {
    val kind =
        when (closedAs) {
            "COMPLETED" -> ActivityKind.Completed
            "NOT_PLANNED" -> ActivityKind.NotPlanned
            "DUPLICATE" -> ActivityKind.ClosedAsDuplicate
            else -> ActivityKind.Closed
        }
    return Change(kind, commit = closer?.toCommit())
}

/** 文かコードへのコメントを添えただけのレビューは、会話として見せるため、出来事にしない */
private fun ActivityNode.toReview(): Change? =
    when (reviewState) {
        "APPROVED" -> Change(ActivityKind.Approved)
        "CHANGES_REQUESTED" -> Change(ActivityKind.ChangesRequested)
        "DISMISSED" -> Change(ActivityKind.DismissedReview)
        else -> null
    }
