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
    Commit("コミット", Glyph.Commit),
    CommitReferenced("コミットから参照", Glyph.Commit),
    ForcePushed("force push", Glyph.Commit, isCommit = true),
    BaseForcePushed("base を force push", Glyph.Commit, isCommit = true),
    BaseChanged("base を変更", Glyph.Branch),
    BaseChangeFailed("base を変更できなかった", Glyph.Branch, Tone.Bad),
    BranchDeleted("ブランチを削除", Glyph.Branch),
    BranchRestored("ブランチを復元", Glyph.Branch),
    BaseDeleted("base のブランチを削除", Glyph.Branch),
    Deployed("デプロイ", Glyph.Package),

    // 状態
    Drafted("Draft に戻した", Glyph.Draft),
    Readied("Ready for review にした", Glyph.Open, Tone.Good),
    Merged("マージ", Glyph.Merge, Tone.Done),
    Closed("閉じた", Glyph.Close, Tone.Bad),
    Completed("完了にした", Glyph.Passed, Tone.Done),
    NotPlanned("Not planned にした", Glyph.SlashedCircle),
    ClosedAsDuplicate("Duplicate にした", Glyph.IssueDuplicate),
    Reopened("開き直した", Glyph.Undo, Tone.Good),
    AutoMergeEnabled("自動マージを有効にした", Glyph.Merge),
    AutoMergeDisabled("自動マージを取り消した", Glyph.Merge),
    Queued("マージキューに追加", Glyph.Merge),
    Dequeued("マージキューから削除", Glyph.Merge),
    Stacked("スタックに追加", Glyph.Files),
    Unstacked("スタックから削除", Glyph.Files),

    // レビュー
    ReviewRequested("レビューを依頼", Glyph.Reviewer, group = Group.Reviewers),
    ReviewRequestRemoved("レビューの依頼を取り消した", Glyph.Reviewer, group = Group.Reviewers),
    Approved("承認", Glyph.Check, Tone.Good),
    ChangesRequested("変更を要求", Glyph.Changes, Tone.Bad),
    ReviewDismissed("レビューを却下", Glyph.Forbidden),
    DismissedReview("レビュー (却下済み)", Glyph.Reviewer),

    // 分類と担当
    Labeled("ラベルを追加", Glyph.Tag, group = Group.Labels),
    Unlabeled("ラベルを削除", Glyph.Tag, group = Group.Labels),
    Assigned("担当者に追加", Glyph.Person, group = Group.Assignees),
    Unassigned("担当者から削除", Glyph.Person, group = Group.Assignees),
    Milestoned("マイルストーンに追加", Glyph.Tasks),
    Demilestoned("マイルストーンから削除", Glyph.Tasks),
    TypeAdded("種類を設定", Glyph.Issue),
    TypeChanged("種類を変更", Glyph.Issue),
    TypeRemoved("種類を削除", Glyph.Issue),
    FieldAdded("項目を設定", Glyph.Table),
    FieldChanged("項目を変更", Glyph.Table),
    FieldRemoved("項目を削除", Glyph.Table),

    // ほかの PR と Issue
    Referenced("ここを参照", Glyph.Link),
    ClosingReferenced("ここを閉じる PR から参照", Glyph.Link),
    Connected("つなげた", Glyph.Link),
    Disconnected("つながりを外した", Glyph.Link),
    MarkedAsDuplicate("重複の印を追加", Glyph.IssueDuplicate),
    UnmarkedAsDuplicate("重複の印を削除", Glyph.IssueDuplicate),
    ParentAdded("親の Issue を設定", Glyph.ArrowUp),
    ParentRemoved("親の Issue を外した", Glyph.ArrowUp),
    SubIssueAdded("sub-issue を追加", Glyph.SubIssues, group = Group.SubIssues),
    SubIssueRemoved("sub-issue を削除", Glyph.SubIssues, group = Group.SubIssues),
    BlockedByAdded("Blocked by に追加", Glyph.Forbidden, group = Group.BlockedBy),
    BlockedByRemoved("Blocked by から削除", Glyph.Forbidden, group = Group.BlockedBy),
    BlockingAdded("Blocking に追加", Glyph.Forbidden, group = Group.Blocking),
    BlockingRemoved("Blocking から削除", Glyph.Forbidden, group = Group.Blocking),

    // 会話の管理
    Renamed("題名を変更", Glyph.Edit),
    Locked("会話をロック", Glyph.Lock),
    Unlocked("会話のロックを解除", Glyph.Unlock),
    Pinned("Issue を固定", Glyph.Place),
    Unpinned("Issue の固定を解除", Glyph.Place),
    CommentPinned("コメントを固定", Glyph.Place),
    CommentUnpinned("コメントの固定を解除", Glyph.Place),
    CommentDeleted("コメントを削除", Glyph.TalkOff),
    Transferred("別のリポジトリから移動", Glyph.Forward),
    ConvertedToDiscussion("Discussion に変換", Glyph.Talk),
    ;

    /** 状態の変化を示す色 */
    internal enum class Tone { Quiet, Good, Bad, Done }

    internal enum class Group { Labels, Assignees, Reviewers, SubIssues, BlockedBy, Blocking }
}
