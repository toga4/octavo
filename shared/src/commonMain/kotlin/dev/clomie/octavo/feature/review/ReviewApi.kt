package dev.clomie.octavo.feature.review

import dev.clomie.octavo.core.diff.DiffLine
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.diff.numberIn
import dev.clomie.octavo.core.diff.parsePatch
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ActorNode
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.get
import dev.clomie.octavo.core.github.graphql
import dev.clomie.octavo.core.github.mutate
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.fenced
import dev.clomie.octavo.core.notes.findIn
import kotlinx.serialization.Serializable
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
) {
    /** GitHub は、結論が Approve でないレビューを、コメントが 1 つも無いと受け付けない */
    val canSend: Boolean get() = verdict == Verdict.Approve || notes.isNotEmpty() || text.isNotBlank()
}

/** レビューを送る PR */
data class ReviewTarget(
    val id: String,
    /** 先端のコミット */
    val commit: String,
    val author: Actor,
    /** ブラウザなどで書き始めて、まだ送っていないレビューがある。GitHub は、これが残っていると、次のレビューを受け付けない */
    val hasPendingReview: Boolean,
) {
    /** [seen] のコミットを見て書いたレビューを、送れることを確かめる */
    fun requireReviewable(seen: String) {
        if (commit != seen) throw GitHubException.Refused("This pull request was updated. Reopen the diff, then submit")
        if (hasPendingReview) {
            throw GitHubException
                .Refused("You have a pending review on GitHub. Submit or discard it in the browser first")
        }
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
            id = pull.id,
            commit = pull.headRefOid,
            author = pull.author?.toActor() ?: Actor.Ghost,
            hasPendingReview = pull.reviews.totalCount > 0,
        )
    }

    /**
     * [review] を、1 回でまとめて送る。
     *
     * GitHub は、差分に無い行へのコメントが 1 つでもあると、レビュー全体を断る。
     * そのため、行を見つけられないコメントは、コードを添えて PR 全体へのコメントに入れる。
     */
    suspend fun send(
        ref: PullRequestRef,
        review: Review,
    ) {
        val target = target(ref)
        target.requireReviewable(review.commit)
        val lines = linesOf(ref, review.notes.mapTo(mutableSetOf()) { it.path })
        val placed = review.notes.associateWith { note -> note.placeIn(lines[note.path].orEmpty()) }
        val unplaced = placed.filterValues { it == null }.keys
        val body = (listOf(review.text.trim()) + unplaced.map { it.quoted() }).filter { it.isNotEmpty() }
        gitHub.mutate("addPullRequestReview") {
            put("pullRequestId", target.id)
            put("commitOID", review.commit)
            put("event", review.verdict.event)
            put("body", body.joinToString("\n\n"))
            putJsonArray("threads") {
                for ((note, range) in placed) {
                    if (range == null) continue
                    addJsonObject {
                        put("path", note.path)
                        put("body", note.text.trim())
                        put("side", note.side.api)
                        put("line", range.last)
                        if (range.first < range.last) {
                            put("startSide", note.side.api)
                            put("startLine", range.first)
                        }
                    }
                }
            }
        }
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

        const val PULL_QUERY = """
            query(${'$'}owner: String!, ${'$'}repo: String!, ${'$'}number: Int!) {
              repository(owner: ${'$'}owner, name: ${'$'}repo) {
                pullRequest(number: ${'$'}number) {
                  id headRefOid
                  author { ${ActorNode.FIELDS} }
                  reviews(first: 1, states: PENDING) { totalCount }
                }
              }
            }
        """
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
    /** GitHub は、送る前のレビューを、書いた本人にだけ返す */
    val reviews: Count,
)

@Serializable
private class Count(
    val totalCount: Int,
)

@Serializable
private class FileNode(
    val filename: String,
    val patch: String? = null,
)
