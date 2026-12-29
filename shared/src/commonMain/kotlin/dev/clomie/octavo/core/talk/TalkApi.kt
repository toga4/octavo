package dev.clomie.octavo.core.talk

import dev.clomie.octavo.core.commit.CommitApi
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.numberIn
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.post.PostNode
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceApi
import dev.clomie.octavo.core.post.addComment
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put

class TalkApi(
    private val gitHub: GitHubClient,
) {
    val sources = SourceApi(gitHub)
    val suggestions = SuggestionApi(gitHub, CommitApi(gitHub))

    /** コードへのコメントと PR 全体へのコメントを、最後に書き込みがあった会話から順に返す */
    suspend fun load(ref: PullRequestRef): TalkList =
        coroutineScope {
            val firstThreads = async { page<ThreadNode>(ref, "reviewThreads", ThreadNode.FIELDS) }
            val threads =
                async {
                    val first = firstThreads.await()
                    all(ref, "reviewThreads", ThreadNode.FIELDS, first).map { async { toTalk(it, first.canCommit) } }
                }
            val comments = async { posts(ref, "comments", PostNode.FIELDS, EditableBody.Kind.Comment) }
            val reviews = async { posts(ref, "reviews", PostNode.FIELDS_IN_REVIEW, EditableBody.Kind.Review) }
            TalkList(
                // 行番号と同じ応答から読む。別に読むと、その間の push で行番号と合わなくなる
                headCommit = firstThreads.await().headRefOid,
                talks =
                    (threads.await().awaitAll() + comments.await() + reviews.await())
                        .filter { it.posts.isNotEmpty() }
                        .sortedByDescending { it.updatedAt },
            )
        }

    /** GitHub に [text] を書き込む */
    suspend fun send(
        ref: PullRequestRef,
        to: Recipient.NewPost,
        text: String,
    ) = when (to) {
        Recipient.Whole -> {
            gitHub.addComment(pull<PullId>(ref, "id") {}.id, text)
        }

        is Recipient.Thread -> {
            gitHub.mutate("addPullRequestReviewThreadReply") {
                put("pullRequestReviewThreadId", to.id)
                put("body", text)
            }
        }
    }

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
        all<PostNode>(ref, list, fields, page(ref, list, fields))
            .filter { it.bodyHTML.isNotBlank() && !it.isMinimized }
            .map { Talk(it.id, listOf(it.toPost(kind))) }

    private suspend inline fun <reified T> all(
        ref: PullRequestRef,
        list: String,
        fields: String,
        first: PullList<T>,
    ): List<T> = first.list.all { page<T>(ref, list, fields, it).list }

    private suspend inline fun <reified T> page(
        ref: PullRequestRef,
        list: String,
        fields: String,
        after: String? = null,
    ): PullList<T> =
        pull(
            ref,
            $$"headRefOid state viewerCanEditFiles isInMergeQueue list: $$list(first: 100, after: $after) { $${Nodes.PAGE_INFO} nodes { $$fields } }",
            $$", $after: String",
        ) { put("after", after) }

    /** PR の [fields] を読む。[variables] は、[fields] が使う変数の宣言 */
    private suspend inline fun <reified T> pull(
        ref: PullRequestRef,
        fields: String,
        variables: String = "",
        crossinline values: JsonObjectBuilder.() -> Unit,
    ): T =
        gitHub
            .graphql<PullData<T>>(
                $$"""
                query($owner: String!, $repo: String!, $number: Int!$$variables) {
                  repository(owner: $owner, name: $repo) { pullRequest(number: $number) { $$fields } }
                }
                """,
            ) {
                put("owner", ref.owner)
                put("repo", ref.repo)
                put("number", ref.number)
                values()
            }.complete()
            .repository.pullRequest

    private suspend fun toTalk(
        thread: ThreadNode,
        /** 利用者が、PR のブランチにコミットできる */
        canCommit: Boolean,
    ): Talk {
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
            canApply = canCommit && thread.isOnCurrentLines && !thread.isResolved,
        )
    }

    private companion object {
        const val NEXT_COMMENTS_QUERY = $$"""
            query($id: ID!, $after: String) {
              node(id: $id) {
                ... on PullRequestReviewThread {
                  comments(first: 100, after: $after) {
                    $${Nodes.PAGE_INFO}
                    nodes { $${PostNode.FIELDS_IN_THREAD} }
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
    val headRefOid: String,
    private val state: String = "",
    private val viewerCanEditFiles: Boolean = false,
    private val isInMergeQueue: Boolean = false,
    val list: Nodes<T>,
) {
    val canCommit: Boolean get() = state == "OPEN" && viewerCanEditFiles && !isInMergeQueue
}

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
    val comments: Nodes<PostNode>,
)

@Serializable
private class ThreadNode(
    val id: String,
    val isResolved: Boolean,
    val viewerCanReply: Boolean,
    val viewerCanResolve: Boolean,
    val viewerCanUnresolve: Boolean,
    val path: String,
    private val diffSide: String,
    private val startDiffSide: String? = null,
    private val isOutdated: Boolean = false,
    /** 今の差分での行番号。後の変更で行が無くなっていれば null */
    val line: Int? = null,
    val originalStartLine: Int? = null,
    /** 書いた時点の行番号。ファイル全体へのコメントでは null */
    val originalLine: Int? = null,
    val comments: Nodes<PostNode>,
) {
    /** 今の PR にある行を指している。消した行と、後の変更で変わった行への提案は、取り込めない */
    val isOnCurrentLines: Boolean
        get() = line != null && !isOutdated && diffSide == "RIGHT" && startDiffSide != "LEFT"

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
                "path diffSide startDiffSide isOutdated line originalStartLine originalLine " +
                "comments(first: 100) { ${Nodes.PAGE_INFO} nodes { ${PostNode.FIELDS_IN_THREAD} } }"
    }
}
