package dev.clomie.octavo.core.github

import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.markdown.toggleTaskIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** GitHub にある、書き換えられる本文 */
data class EditableBody(
    val kind: Kind,
    val id: String,
) {
    enum class Kind(
        internal val mutation: String,
        internal val idName: String,
    ) {
        Pull("updatePullRequest", "pullRequestId"),
        Issue("updateIssue", "id"),
        Comment("updateIssueComment", "id"),
        Review("updatePullRequestReview", "pullRequestReviewId"),
        ReviewComment("updatePullRequestReviewComment", "pullRequestReviewCommentId"),
    }
}

/**
 * [body] の [index] 番目のチェックボックスを切り替える。[shown] は、画面に見せていた、切り替える前のチェックボックスである。
 *
 * GitHub には、チェックボックスだけを変える API が無く、本文をまるごと書き換える。
 * ほかの人の変更を消したり、別の項目を変えたりしないように、直前に読み直し、画面と違えば変えずに失敗にする。
 */
suspend fun GitHubClient.toggleTask(
    body: EditableBody,
    shown: List<MarkdownTask>,
    index: Int,
) {
    val current = graphql<BodyData>(BODY_QUERY) { put("id", body.id) }.complete().node
    val tasks = readMarkdown(current.bodyHTML).tasks()
    if (tasks != shown) throw GitHubException.Refused("本文が書き換えられていたため、チェックを変えなかった")
    val markdown =
        toggleTaskIn(current.body, tasks, index)
            ?: throw GitHubException.Refused("本文の書き方を読み取れないため、チェックを変えなかった")
    mutate(body.kind.mutation) {
        put(body.kind.idName, body.id)
        put("body", markdown)
    }
}

private const val BODY_QUERY = "query(\$id: ID!) { node(id: \$id) { ... on Comment { body bodyHTML } } }"

@Serializable
private class BodyData(
    val node: BodyNode,
)

@Serializable
private class BodyNode(
    val body: String,
    val bodyHTML: String,
)
