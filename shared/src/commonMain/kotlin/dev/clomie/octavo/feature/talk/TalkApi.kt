package dev.clomie.octavo.feature.talk

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.numberIn
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.toggleTask
import dev.clomie.octavo.core.markdown.MarkdownTask
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.reaction.ReactionGroupNode
import dev.clomie.octavo.core.reaction.ReactionKind
import dev.clomie.octavo.core.reaction.setReaction
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlin.time.Instant

class TalkApi(
    private val gitHub: GitHubClient,
) {
    /** コードへのコメントと PR 全体へのコメントを、始まった順に返す */
    suspend fun load(ref: PullRequestRef): List<Talk> =
        coroutineScope {
            val threads =
                async { all<ThreadNode>(ref, "reviewThreads", ThreadNode.FIELDS).map { async { toTalk(it) } } }
            val comments = async { posts(ref, "comments", CommentNode.FIELDS, EditableBody.Kind.Comment) }
            val reviews = async { posts(ref, "reviews", CommentNode.FIELDS_IN_REVIEW, EditableBody.Kind.Review) }
            (threads.await().awaitAll() + comments.await() + reviews.await())
                .filter { it.posts.isNotEmpty() }
                .sortedBy { it.posts.first().createdAt }
        }

    /** [body] の、画面に見せていた [shown] の [index] 番目のチェックボックスを切り替える */
    suspend fun toggleTask(
        body: EditableBody,
        shown: List<MarkdownTask>,
        index: Int,
    ) = gitHub.toggleTask(body, shown, index)

    /** GitHub に [text] を書き込む */
    suspend fun send(
        ref: PullRequestRef,
        to: Recipient,
        text: String,
    ) = when (to) {
        Recipient.Pull -> {
            val pullId = pull<PullId>(ref, "id") {}.id
            gitHub.mutate("addComment") {
                put("subjectId", pullId)
                put("body", text)
            }
        }

        is Recipient.Thread -> {
            gitHub.mutate("addPullRequestReviewThreadReply") {
                put("pullRequestReviewThreadId", to.id)
                put("body", text)
            }
        }
    }

    suspend fun setReaction(
        subjectId: String,
        kind: ReactionKind,
        isOn: Boolean,
    ) = gitHub.setReaction(subjectId, kind, isOn)

    suspend fun setResolved(
        threadId: String,
        isResolved: Boolean,
    ) = gitHub.mutate(if (isResolved) "resolveReviewThread" else "unresolveReviewThread") { put("threadId", threadId) }

    /** コードに付いていない文。文を添えていないレビューを除く */
    private suspend fun posts(
        ref: PullRequestRef,
        list: String,
        fields: String,
        kind: EditableBody.Kind,
    ): List<Talk> =
        all<CommentNode>(ref, list, fields)
            .filter { it.bodyHTML.isNotBlank() && !it.isMinimized }
            .map { Talk(it.id, listOf(it.toPost(kind))) }

    private suspend inline fun <reified T> all(
        ref: PullRequestRef,
        list: String,
        fields: String,
    ): List<T> = page<T>(ref, list, fields, after = null).all { page(ref, list, fields, it) }

    private suspend inline fun <reified T> page(
        ref: PullRequestRef,
        list: String,
        fields: String,
        after: String?,
    ): Nodes<T> =
        pull<PullList<T>>(
            ref,
            "list: $list(first: 100, after: ${'$'}after) { ${Nodes.PAGE_INFO} nodes { $fields } }",
            ", ${'$'}after: String",
        ) { put("after", after) }.list

    /** PR の [fields] を読む。[variables] は、[fields] が使う変数の宣言 */
    private suspend inline fun <reified T> pull(
        ref: PullRequestRef,
        fields: String,
        variables: String = "",
        crossinline values: JsonObjectBuilder.() -> Unit,
    ): T =
        gitHub
            .graphql<PullData<T>>(
                """
                query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!$variables) {
                  repository(owner: ${'$'}owner, name: ${'$'}repo) { pullRequest(number: ${'$'}number) { $fields } }
                }
                """,
            ) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                values()
            }.complete()
            .repository.pullRequest

    private suspend fun toTalk(thread: ThreadNode): Talk {
        val comments =
            thread.comments.all { after ->
                gitHub
                    .graphql<NextCommentsData>(NEXT_COMMENTS_QUERY) {
                        put("id", thread.id)
                        put("after", after)
                    }.complete()
                    .node.comments
            }
        return Talk(
            id = thread.id,
            posts = comments.filter { !it.isMinimized }.map { it.toPost(EditableBody.Kind.ReviewComment) },
            place = thread.toPlace(comments.firstOrNull()?.diffHunk),
            isResolved = thread.isResolved,
            canReply = thread.viewerCanReply,
            canResolve = if (thread.isResolved) thread.viewerCanUnresolve else thread.viewerCanResolve,
        )
    }

    private companion object {
        const val NEXT_COMMENTS_QUERY = """
            query(${'$'}id: ID!, ${'$'}after: String) {
              node(id: ${'$'}id) {
                ... on PullRequestReviewThread {
                  comments(first: 100, after: ${'$'}after) {
                    ${Nodes.PAGE_INFO}
                    nodes { ${CommentNode.FIELDS_IN_THREAD} }
                  }
                }
              }
            }
        """
    }
}

@Serializable
private class PullData<T>(
    val repository: RepositoryNode<T>,
)

@Serializable
private class RepositoryNode<T>(
    val pullRequest: T,
)

@Serializable
private class PullList<T>(
    val list: Nodes<T>,
)

@Serializable
private class PullId(
    val id: String,
)

@Serializable
private class NextCommentsData(
    val node: CommentsNode,
)

@Serializable
private class CommentsNode(
    val comments: Nodes<CommentNode>,
)

/** PR 全体へのコメント・レビューに添えた文・コードへのコメント */
@Serializable
private class CommentNode(
    val id: String,
    val author: ActorNode? = null,
    val createdAt: Instant,
    val bodyHTML: String,
    /** GitHub が畳んで見せるコメント */
    val isMinimized: Boolean,
    val viewerCanUpdate: Boolean,
    val viewerCanReact: Boolean,
    val reactionGroups: List<ReactionGroupNode>? = null,
    /** レビューと、コードへのコメントだけが持つ */
    val state: String? = null,
    /** コードへのコメントだけが持つ */
    val diffHunk: String? = null,
) {
    fun toPost(kind: EditableBody.Kind) =
        Post(
            author = author?.toActor() ?: Actor.Ghost,
            createdAt = createdAt,
            body = readMarkdown(bodyHTML),
            reactions = ReactionGroupNode.toReactions(id, viewerCanReact, reactionGroups),
            editableBody = if (viewerCanUpdate) EditableBody(kind, id) else null,
            isPending = state == "PENDING",
        )

    companion object {
        const val FIELDS =
            "id author { ${ActorNode.FIELDS} } createdAt bodyHTML isMinimized viewerCanUpdate " +
                ReactionGroupNode.FIELDS
        const val FIELDS_IN_REVIEW = "$FIELDS state"
        const val FIELDS_IN_THREAD = "$FIELDS_IN_REVIEW diffHunk"
    }
}

@Serializable
private class ThreadNode(
    val id: String,
    val isResolved: Boolean,
    val viewerCanReply: Boolean,
    val viewerCanResolve: Boolean,
    val viewerCanUnresolve: Boolean,
    val path: String,
    val diffSide: String,
    /** 今の差分での行番号。後の変更で行が無くなっていれば null */
    val line: Int? = null,
    val originalStartLine: Int? = null,
    /** 書いた時点の行番号。ファイル全体へのコメントでは null */
    val originalLine: Int? = null,
    val comments: Nodes<CommentNode>,
) {
    fun toPlace(diffHunk: String?): TalkPlace {
        val side = if (diffSide == "LEFT") DiffSide.Before else DiffSide.After
        val lines = originalLine?.let { minOf(originalStartLine ?: it, it)..it }
        val hunkLines = diffHunk?.let(::parsePatch).orEmpty().flatMap { it.lines }
        return TalkPlace(
            position = DiffPosition(path, side, line),
            lines = lines,
            code = if (lines == null) emptyList() else hunkLines.filter { it.numberIn(side) in lines }.map { it.text },
        )
    }

    companion object {
        const val FIELDS =
            "id isResolved viewerCanReply viewerCanResolve viewerCanUnresolve " +
                "path diffSide line originalStartLine originalLine " +
                "comments(first: 100) { ${Nodes.PAGE_INFO} nodes { ${CommentNode.FIELDS_IN_THREAD} } }"
    }
}
