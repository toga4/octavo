package dev.clomie.octavo.core.talk

import dev.clomie.octavo.core.code.lineText
import dev.clomie.octavo.core.code.placeText
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.post.Post
import kotlin.time.Instant

/** PR のすべての会話 */
data class TalkList(
    /** 会話の行番号 ([TalkPlace.position]) が合う差分の、先端のコミット */
    val headCommit: String,
    val talks: List<Talk>,
)

/** 返信をまとめた、1 つの会話 */
data class Talk(
    val id: String,
    val posts: List<Post>,
    /** コードへのコメントが指す場所。PR 全体へのコメントでは null */
    val place: TalkPlace? = null,
    val isResolved: Boolean = false,
    /** PR 全体へのコメントでは false。GitHub には、そのコメントに返信する方法が無い */
    val canReply: Boolean = false,
    /** 解決済みにしたり、未解決に戻したりできる */
    val canResolve: Boolean = false,
    /** コメントで提案された変更を、PR のブランチにコミットできる */
    val canApply: Boolean = false,
) {
    val isUnresolved: Boolean get() = place != null && !isResolved

    /** 最後の書き込みの日時 */
    val updatedAt: Instant get() = posts.last().createdAt
}

/** コメントを付けたコード */
data class TalkPlace(
    /** PR の最新の差分での場所。後の変更で行が無くなっていれば、ファイルだけを指す */
    val position: DiffPosition,
    /** 書いた時点の行番号。ファイル全体へのコメントでは null */
    val lines: IntRange?,
    /** 書いた時点の行 */
    val code: List<String>,
) {
    /** 書いた時点の行番号。ファイル全体へのコメントでは null */
    val range: String? get() = lines?.let { lineText(it.first, it.last) }

    /** ファイルの名前と、書いた時点の行番号 */
    val label: String get() = placeText(position.path, range)
}
