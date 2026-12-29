package dev.clomie.octavo.core.github

import dev.clomie.octavo.core.markdown.MarkdownHtml
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.markdown.toggleTaskIn
import kotlinx.serialization.SerialName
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
        /** 本文のほかに題名を持つ */
        val hasTitle: Boolean = false,
    ) {
        Pull("updatePullRequest", "pullRequestId", hasTitle = true),
        Issue("updateIssue", "id", hasTitle = true),
        Comment("updateIssueComment", "id"),
        Review("updatePullRequestReview", "pullRequestReviewId"),
        ReviewComment("updatePullRequestReviewComment", "pullRequestReviewCommentId"),
        Discussion("updateDiscussion", "discussionId", hasTitle = true),
        DiscussionComment("updateDiscussionComment", "commentId"),
        ProjectDraft("updateProjectV2DraftIssue", "draftIssueId", hasTitle = true),
    }
}

/** GitHub にある文の、書いたとおりの Markdown */
data class SourceText(
    /** コメントには無い */
    val title: String?,
    val body: String,
)

/** [body] の今の文を読む */
suspend fun GitHubClient.readSource(body: EditableBody): SourceText {
    val node = graphql<SourceData>(SOURCE_QUERY) { put("id", body.id) }.complete().node
    // GitHub の Web で書いた文の改行は CRLF になる
    return SourceText(node.title, node.body.replace("\r\n", "\n"))
}

/** [body] の文を [text] に書き換える。題名の無い [text] では、題名を変えない */
suspend fun GitHubClient.writeSource(
    body: EditableBody,
    text: SourceText,
) = mutate(body.kind.mutation) {
    put(body.kind.idName, body.id)
    text.title?.let { put("title", it) }
    put("body", text.body)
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
    val tasks = current.shown.tasks()
    if (tasks != shown) throw GitHubException.Refused("Not changed because someone else edited the description")
    val markdown =
        toggleTaskIn(current.body, tasks, index)
            ?: throw GitHubException.Refused("Not changed because the description could not be parsed")
    writeSource(body, SourceText(title = null, markdown))
}

private const val SOURCE_QUERY =
    "query(\$id: ID!) { node(id: \$id) { " +
        "... on Comment { body } " +
        "... on PullRequest { title } ... on Issue { title } ... on Discussion { title } " +
        "... on DraftIssue { title body } } }"

private const val BODY_QUERY = "query(\$id: ID!) { node(id: \$id) { ... on Comment { body bodyHTML } } }"

@Serializable
private class BodyData(
    val node: BodyNode,
)

@Serializable
private class BodyNode(
    val body: String,
    @SerialName("bodyHTML") val shown: MarkdownHtml,
)

@Serializable
private class SourceData(
    val node: SourceNode,
)

@Serializable
private class SourceNode(
    val title: String? = null,
    val body: String,
)
