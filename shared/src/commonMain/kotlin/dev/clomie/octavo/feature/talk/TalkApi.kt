package dev.clomie.octavo.feature.talk

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.numberIn
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.readMarkdown
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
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
            val comments = async { all<CommentNode>(ref, "comments", CommentNode.FIELDS) }
            val reviews = async { all<CommentNode>(ref, "reviews", CommentNode.FIELDS) }
            val overall = (comments.await() + reviews.await()).filter { it.isShown }
            (threads.await().awaitAll() + overall.map { Talk(it.id, listOf(it.toPost())) })
                .filter { it.posts.isNotEmpty() }
                .sortedBy { it.posts.first().createdAt }
        }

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
        gitHub
            .graphql<PullData<T>>(
                """
                query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!, ${'$'}after: String) {
                  repository(owner: ${'$'}owner, name: ${'$'}repo) {
                    pullRequest(number: ${'$'}number) {
                      list: $list(first: 100, after: ${'$'}after) { ${Nodes.PAGE_INFO} nodes { $fields } }
                    }
                  }
                }
                """,
            ) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                put("after", after)
            }.complete()
            .repository.pullRequest.list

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
            posts = comments.filter { !it.isMinimized }.map { it.toPost() },
            place = thread.toPlace(comments.firstOrNull()?.diffHunk),
            isResolved = thread.isResolved,
        )
    }

    private companion object {
        const val NEXT_COMMENTS_QUERY = """
            query(${'$'}id: ID!, ${'$'}after: String) {
              node(id: ${'$'}id) {
                ... on PullRequestReviewThread {
                  comments(first: 100, after: ${'$'}after) {
                    ${Nodes.PAGE_INFO}
                    nodes { ${ThreadCommentNode.FIELDS} }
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
    val pullRequest: PullNode<T>,
)

@Serializable
private class PullNode<T>(
    val list: Nodes<T>,
)

@Serializable
private class NextCommentsData(
    val node: CommentsNode,
)

@Serializable
private class CommentsNode(
    val comments: Nodes<ThreadCommentNode>,
)

/** PR 全体へのコメントと、レビューに添えた文 */
@Serializable
private class CommentNode(
    val id: String,
    val author: ActorNode? = null,
    val createdAt: Instant,
    val bodyHTML: String,
    val isMinimized: Boolean,
) {
    /** 文を添えていないレビューと、GitHub が畳んで見せるコメントを除く */
    val isShown get() = bodyHTML.isNotBlank() && !isMinimized

    fun toPost() = Post(author?.toActor() ?: Actor.Ghost, createdAt, readMarkdown(bodyHTML))

    companion object {
        const val FIELDS = "id author { ${ActorNode.FIELDS} } createdAt bodyHTML isMinimized"
    }
}

@Serializable
private class ThreadCommentNode(
    val author: ActorNode? = null,
    val createdAt: Instant,
    val bodyHTML: String,
    val isMinimized: Boolean,
    val diffHunk: String,
) {
    fun toPost() = Post(author?.toActor() ?: Actor.Ghost, createdAt, readMarkdown(bodyHTML))

    companion object {
        const val FIELDS = "author { ${ActorNode.FIELDS} } createdAt bodyHTML isMinimized diffHunk"
    }
}

@Serializable
private class ThreadNode(
    val id: String,
    val isResolved: Boolean,
    val path: String,
    val diffSide: String,
    /** 今の差分での行番号。後の変更で行が無くなっていれば null */
    val line: Int? = null,
    val originalStartLine: Int? = null,
    /** 書いた時点の行番号。ファイル全体へのコメントでは null */
    val originalLine: Int? = null,
    val comments: Nodes<ThreadCommentNode>,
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
            "id isResolved path diffSide line originalStartLine originalLine " +
                "comments(first: 100) { ${Nodes.PAGE_INFO} nodes { ${ThreadCommentNode.FIELDS} } }"
    }
}
