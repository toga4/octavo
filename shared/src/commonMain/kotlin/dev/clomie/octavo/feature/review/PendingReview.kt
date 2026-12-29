package dev.clomie.octavo.feature.review

import dev.clomie.octavo.core.code.lineText
import dev.clomie.octavo.core.code.placeText
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.notes.Note
import kotlinx.serialization.Serializable

/** GitHub にある、まだ送っていないレビュー。書いた本人だけに見える */
data class PendingReview(
    val id: String,
    /** PR 全体へのコメント */
    val text: String,
    val comments: List<PendingComment>,
) {
    /** [note] を GitHub に足した後の、このレビュー */
    internal fun plus(note: Note) =
        copy(comments = comments + PendingComment("note-${note.id}", placeText(note.path, note.range), note.text))

    /** [other] と同じものを送ることになる */
    internal fun matches(other: PendingReview) =
        id == other.id && text == other.text && comments.map { it.text.trim() } == other.comments.map { it.text.trim() }
}

/** まだ送っていないレビューの、コードへのコメント */
data class PendingComment(
    val id: String,
    /** ファイルの名前と行。ファイル全体へのコメントでは、名前だけ */
    val place: String,
    val text: String,
)

@Serializable
internal class PendingReviewNode(
    val id: String,
    private val body: String,
    private val comments: Nodes<PendingCommentNode>,
) {
    /** [loadNext] で、渡した位置の次のコメントを読む */
    suspend fun toPending(loadNext: suspend (after: String) -> Nodes<PendingCommentNode>) =
        PendingReview(id, body, comments.all(loadNext).map { it.toPending() })

    companion object {
        const val FIELDS =
            "id body comments(first: 100) { ${Nodes.PAGE_INFO} nodes { ${PendingCommentNode.FIELDS} } }"
    }
}

@Serializable
internal class PendingCommentNode(
    private val id: String,
    private val path: String,
    private val body: String,
    /** 今の差分での行。後の変更で行が無くなっていれば null */
    private val startLine: Int? = null,
    private val line: Int? = null,
    /** 書いた時点の行。ファイル全体へのコメントでは null */
    private val originalStartLine: Int? = null,
    private val originalLine: Int? = null,
) {
    fun toPending(): PendingComment {
        val lines =
            if (line != null) {
                lineText(startLine ?: line, line)
            } else {
                originalLine?.let { lineText(originalStartLine ?: it, it) }
            }
        return PendingComment(id, placeText(path, lines), body)
    }

    companion object {
        const val FIELDS = "id path body startLine line originalStartLine originalLine"
    }
}
