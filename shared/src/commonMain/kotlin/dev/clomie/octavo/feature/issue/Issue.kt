package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.post.Post

data class Issue(
    val id: String,
    val ref: IssueRef,
    val title: String,
    val body: Post,
    val status: IssueStatus,
    /** 変えられる先の状態。変えられないときは空 */
    val statusChoices: List<IssueStatus>,
    val assignees: List<Assignee>,
    val canSetAssignees: Boolean,
    val labels: List<Label>,
    val canSetLabels: Boolean,
    val parent: RelatedIssue?,
    /** マージすると、この Issue を閉じる PR */
    val pulls: List<RelatedPull>,
    val subIssues: List<RelatedIssue>,
    /** 新しい順 */
    val comments: List<Post>,
    /** 読めない項目があったときの、GitHub の説明 */
    val error: String? = null,
) {
    /** 本文とコメントのそれぞれを変える */
    internal fun changePosts(change: (Post) -> Post) = copy(body = change(body), comments = comments.map(change))
}

/** 親の Issue か sub-issue */
data class RelatedIssue(
    val ref: IssueRef,
    val title: String,
    val status: IssueStatus,
)

data class RelatedPull(
    val ref: PullRequestRef,
    val title: String,
    val state: PullState,
)
