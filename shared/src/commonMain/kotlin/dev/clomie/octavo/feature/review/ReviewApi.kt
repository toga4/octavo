package dev.clomie.octavo.feature.review

import dev.clomie.octavo.core.diff.DiffLine
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.numberIn
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.fenced
import dev.clomie.octavo.core.notes.findIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** レビューの結論。書きかけのレビューと一緒に、名前を端末に保存する */
@Serializable
enum class Verdict(
    internal val event: String,
) {
    Comment("COMMENT"),
    Approve("APPROVE"),
    RequestChanges("REQUEST_CHANGES"),
}

/** 送るレビュー */
data class Review(
    /** 利用者が見たコミット */
    val commit: String,
    val verdict: Verdict,
    /** PR 全体へのコメント */
    val text: String,
    /** 差分の行へのコメント */
    val notes: List<Note>,
)

/** レビューを送る PR */
data class ReviewTarget(
    val ref: PullRequestRef,
    val id: String,
    /** 先端のコミット */
    val commit: String,
    val author: Actor,
    /** 自分の PR。GitHub は、結論が Comment のレビューだけを受け付ける */
    val isMine: Boolean = false,
    /** ブラウザなどで書き始めて、まだ送っていないレビュー。GitHub は、これが残っていると、次のレビューを受け付けない */
    val pending: PendingReview? = null,
) {
    /** [seen] のコミットを見て書いたレビューを、送れることを確かめる */
    fun requireReviewable(seen: String) {
        if (commit != seen) throw GitHubException.Refused("This pull request was updated. Reopen the diff, then submit")
    }
}

class ReviewApi(
    private val gitHub: GitHubClient,
) {
    suspend fun target(ref: PullRequestRef): ReviewTarget {
        val pull =
            gitHub
                .graphql<PullData>(PULL_QUERY) {
                    put("owner", ref.owner)
                    put("repo", ref.repo)
                    put("number", ref.number)
                }.complete()
                .repository.pullRequest
        return ReviewTarget(
            ref,
            id = pull.id,
            commit = pull.headRefOid,
            author = pull.author?.toActor() ?: Actor.Ghost,
            isMine = pull.viewerDidAuthor,
            pending =
                pull.reviews.nodes
                    .firstOrNull()
                    ?.let { review -> review.toPending { after -> nextComments(review.id, after) } },
        )
    }

    private suspend fun nextComments(
        reviewId: String,
        after: String,
    ): Nodes<PendingCommentNode> =
        gitHub
            .graphql<NextCommentsData>(NEXT_COMMENTS_QUERY) {
                put("id", reviewId)
                put("after", after)
            }.complete()
            .node.comments

    /**
     * [target] に [review] を送る。書きかけのレビューがあれば、そこに [review] を足して送る。
     *
     * GitHub は、差分に無い行へのコメントを受け付けない。
     * そのため、行を見つけられないコメントは、コードを添えて PR 全体へのコメントに入れる。
     */
    suspend fun send(
        target: ReviewTarget,
        review: Review,
        /** コメントを 1 つ、書きかけのレビューに足した */
        onAdd: suspend (Note) -> Unit = {},
    ) {
        target.requireReviewable(review.commit)
        val lines = linesOf(target.ref, review.notes.mapTo(mutableSetOf()) { it.path })
        val placed = review.notes.associateWith { note -> note.placeIn(lines[note.path].orEmpty()) }
        if (target.pending == null) {
            create(target, review, placed)
        } else {
            finish(target.pending, review, placed, onAdd)
        }
    }

    /** 元に戻せない */
    suspend fun discard(pending: PendingReview) =
        gitHub.mutate("deletePullRequestReview") { put("pullRequestReviewId", pending.id) }

    /** 1 回でまとめて送る。差分に無い行へのコメントが 1 つでもあると、GitHub はレビュー全体を断る */
    private suspend fun create(
        target: ReviewTarget,
        review: Review,
        placed: Map<Note, IntRange?>,
    ) = gitHub.mutate("addPullRequestReview") {
        put("pullRequestId", target.id)
        put("commitOID", review.commit)
        put("event", review.verdict.event)
        put("body", bodyOf(listOf(review.text), placed.filterValues { it == null }.keys))
        putJsonArray("threads") {
            for ((note, range) in placed) if (range != null) addJsonObject { putThread(note, range) }
        }
    }

    /**
     * GitHub には、コメントを足すのと送るのを 1 回で行う mutation が無い。
     * 途中で失敗したときに、足したコメントをもう一度足さないように、1 つずつ [onAdd] で伝える。
     */
    private suspend fun finish(
        pending: PendingReview,
        review: Review,
        placed: Map<Note, IntRange?>,
        onAdd: suspend (Note) -> Unit,
    ) {
        val unplaced = mutableListOf<Note>()
        for ((note, range) in placed) {
            if (range != null && add(pending, note, range)) onAdd(note) else unplaced += note
        }
        val body = bodyOf(listOf(pending.text, review.text), unplaced)
        gitHub.mutate("submitPullRequestReview") {
            put("pullRequestReviewId", pending.id)
            put("event", review.verdict.event)
            if (body.isNotEmpty()) put("body", body)
        }
    }

    /** 足せたかを返す。差分に無い行だと、GitHub は、失敗と伝えずに何も足さないことがある */
    private suspend fun add(
        pending: PendingReview,
        note: Note,
        range: IntRange,
    ): Boolean {
        val added =
            gitHub.mutate<AddedThread>("addPullRequestReviewThread", "thread { id }") {
                put("pullRequestReviewId", pending.id)
                putThread(note, range)
            }
        return added.thread != null
    }

    /** [paths] のファイルの、差分にある行 */
    private suspend fun linesOf(
        ref: PullRequestRef,
        paths: Set<String>,
    ): Map<String, List<DiffLine>> {
        val found = mutableMapOf<String, List<DiffLine>>()
        var page = 1
        while (found.size < paths.size) {
            val files: List<FileNode> =
                gitHub.get(
                    "repos",
                    ref.owner,
                    ref.repo,
                    "pulls",
                    "${ref.number}",
                    "files",
                    query = mapOf("per_page" to "$PAGE_SIZE", "page" to "${page++}"),
                )
            for (file in files) {
                if (file.filename in paths) found[file.filename] = parsePatch(file.patch.orEmpty()).flatMap { it.lines }
            }
            if (files.size < PAGE_SIZE) break
        }
        return found
    }

    private companion object {
        const val PAGE_SIZE = 100

        const val PULL_QUERY = $$"""
            query($owner: String!, $repo: String!, $number: Int!) {
              repository(owner: $owner, name: $repo) {
                pullRequest(number: $number) {
                  id headRefOid
                  author { $${ActorNode.FIELDS} } viewerDidAuthor
                  reviews(first: 1, states: PENDING) { nodes { $${PendingReviewNode.FIELDS} } }
                }
              }
            }
        """

        const val NEXT_COMMENTS_QUERY = $$"""
            query($id: ID!, $after: String) {
              node(id: $id) {
                ... on PullRequestReview {
                  comments(first: 100, after: $after) {
                    $${Nodes.PAGE_INFO} nodes { $${PendingCommentNode.FIELDS} }
                  }
                }
              }
            }
        """
    }
}

/** [texts] と、差分に行を見つけられなかったコメントの [unplaced] をつないだ、PR 全体へのコメント */
private fun bodyOf(
    texts: List<String>,
    unplaced: Collection<Note>,
): String =
    (texts.map { it.trim() } + unplaced.map { it.quoted() })
        .filter { it.isNotEmpty() }
        .joinToString("\n\n")

private fun JsonObjectBuilder.putThread(
    note: Note,
    range: IntRange,
) {
    put("path", note.path)
    put("body", note.text.trim())
    put("side", note.side.api)
    put("line", range.last)
    if (range.first < range.last) {
        put("startSide", note.side.api)
        put("startLine", range.first)
    }
}

/** 差分の [lines] のうち、このコメントを付けた行の番号 */
private fun Note.placeIn(lines: List<DiffLine>): IntRange? {
    val sideLines = lines.filter { it.numberIn(side) != null }
    val (first, last) = findIn(sideLines)?.let { sideLines[it.first] to sideLines[it.last] } ?: return null
    return checkNotNull(first.numberIn(side))..checkNotNull(last.numberIn(side))
}

/** 行に付けられないコメントに、何について書いたかを添える */
private fun Note.quoted(): String =
    listOf(
        "`$path` $range",
        fenced(path.substringAfterLast('/').substringAfterLast('.', ""), code),
        text.trim(),
    ).joinToString("\n")

private val DiffSide.api: String
    get() =
        when (this) {
            DiffSide.Before -> "LEFT"
            DiffSide.After -> "RIGHT"
        }

@Serializable
private class PullData(
    val repository: RepositoryNode,
)

@Serializable
private class RepositoryNode(
    val pullRequest: PullNode,
)

@Serializable
private class PullNode(
    val id: String,
    val headRefOid: String,
    val author: ActorNode? = null,
    val viewerDidAuthor: Boolean,
    /** GitHub は、送る前のレビューを、書いた本人にだけ返す。1 人が書きかけにできるレビューは、PR ごとに 1 つである */
    val reviews: PendingReviewsNode,
)

@Serializable
private class PendingReviewsNode(
    val nodes: List<PendingReviewNode>,
)

@Serializable
private class NextCommentsData(
    val node: CommentsNode,
)

@Serializable
private class CommentsNode(
    val comments: Nodes<PendingCommentNode>,
)

@Serializable
private class AddedThread(
    val thread: ThreadNode? = null,
)

@Serializable
private class ThreadNode(
    val id: String,
)

@Serializable
private class FileNode(
    val filename: String,
    val patch: String? = null,
)
