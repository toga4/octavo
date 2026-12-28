package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.core.design.Glyph

/** 出来事の種類と、その見せ方 */
enum class ActivityKind(
    val text: String,
    internal val glyph: Glyph,
    internal val tone: Tone = Tone.Quiet,
    /** 続けて行うことが多い操作の種類。同じ種類が続いたら、1 つの出来事にまとめる */
    internal val group: Group? = null,
    /** 値が、コミットの番号である */
    internal val isCommit: Boolean = false,
) {
    // コード
    Commit("committed", Glyph.Commit),
    CommitReferenced("referenced this in a commit", Glyph.Commit),
    ForcePushed("force-pushed", Glyph.Commit, isCommit = true),
    BaseForcePushed("force-pushed the base branch", Glyph.Commit, isCommit = true),
    BaseChanged("changed the base branch", Glyph.Branch),
    BaseChangeFailed("could not change the base branch", Glyph.Branch, Tone.Bad),
    BranchDeleted("deleted the branch", Glyph.Branch),
    BranchRestored("restored the branch", Glyph.Branch),
    BaseDeleted("deleted the base branch", Glyph.Branch),
    Deployed("deployed", Glyph.Package),

    // 状態
    Drafted("converted to draft", Glyph.Draft),
    Readied("marked as ready for review", Glyph.Open, Tone.Good),
    Merged("merged", Glyph.Merge, Tone.Done),
    Closed("closed", Glyph.Close, Tone.Bad),
    PullClosed("closed", Glyph.PullClosed, Tone.Bad),
    Completed("closed as completed", Glyph.Passed, Tone.Done),
    NotPlanned("closed as not planned", Glyph.SlashedCircle),
    ClosedAsDuplicate("closed as duplicate", Glyph.IssueDuplicate),
    Reopened("reopened", Glyph.Undo, Tone.Good),
    AutoMergeEnabled("enabled auto-merge", Glyph.Merge),
    AutoMergeDisabled("disabled auto-merge", Glyph.Merge),
    Queued("added to the merge queue", Glyph.Merge),
    Dequeued("removed from the merge queue", Glyph.Merge),
    Stacked("added to a stack", Glyph.Files),
    Unstacked("removed from a stack", Glyph.Files),

    // レビュー
    ReviewRequested("requested review from", Glyph.Reviewer, group = Group.Reviewers),
    ReviewRequestRemoved("removed the review request for", Glyph.Reviewer, group = Group.Reviewers),
    Approved("approved", Glyph.Check, Tone.Good),
    ChangesRequested("requested changes", Glyph.Changes, Tone.Bad),
    ReviewDismissed("dismissed a review", Glyph.Forbidden),
    DismissedReview("reviewed (dismissed)", Glyph.Reviewer),

    // 分類と担当
    Labeled("labeled", Glyph.Tag, group = Group.Labels),
    Unlabeled("unlabeled", Glyph.Tag, group = Group.Labels),
    Assigned("assigned", Glyph.Person, group = Group.Assignees),
    Unassigned("unassigned", Glyph.Person, group = Group.Assignees),
    Milestoned("added to milestone", Glyph.Tasks),
    Demilestoned("removed from milestone", Glyph.Tasks),
    TypeAdded("set the type", Glyph.Issue),
    TypeChanged("changed the type", Glyph.Issue),
    TypeRemoved("removed the type", Glyph.Issue),
    FieldAdded("set a field", Glyph.Table),
    FieldChanged("changed a field", Glyph.Table),
    FieldRemoved("removed a field", Glyph.Table),

    // ほかの PR と Issue
    Referenced("referenced this", Glyph.Link),
    ClosingReferenced("linked a pull request that will close this", Glyph.Link),
    Connected("linked", Glyph.Link),
    Disconnected("unlinked", Glyph.Link),
    MarkedAsDuplicate("marked as duplicate", Glyph.IssueDuplicate),
    UnmarkedAsDuplicate("unmarked as duplicate", Glyph.IssueDuplicate),
    ParentAdded("added a parent issue", Glyph.ArrowUp),
    ParentRemoved("removed a parent issue", Glyph.ArrowUp),
    SubIssueAdded("added sub-issues", Glyph.SubIssues, group = Group.SubIssues),
    SubIssueRemoved("removed sub-issues", Glyph.SubIssues, group = Group.SubIssues),
    BlockedByAdded("marked as blocked by", Glyph.Forbidden, group = Group.BlockedBy),
    BlockedByRemoved("unmarked as blocked by", Glyph.Forbidden, group = Group.BlockedBy),
    BlockingAdded("marked as blocking", Glyph.Forbidden, group = Group.Blocking),
    BlockingRemoved("unmarked as blocking", Glyph.Forbidden, group = Group.Blocking),

    // 会話の管理
    Renamed("changed the title", Glyph.Edit),
    Locked("locked the conversation", Glyph.Lock),
    Unlocked("unlocked the conversation", Glyph.Unlock),
    Pinned("pinned this issue", Glyph.Pin),
    Unpinned("unpinned this issue", Glyph.Pin),
    CommentPinned("pinned a comment", Glyph.Pin),
    CommentUnpinned("unpinned a comment", Glyph.Pin),
    CommentDeleted("deleted a comment", Glyph.TalkOff),
    Transferred("transferred from another repository", Glyph.Forward),
    ConvertedToDiscussion("converted to a discussion", Glyph.Talk),
    ;

    /** 状態の変化を示す色 */
    internal enum class Tone { Quiet, Good, Bad, Done }

    internal enum class Group { Labels, Assignees, Reviewers, SubIssues, BlockedBy, Blocking }
}
