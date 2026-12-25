package dev.clomie.octavo.core.talk

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.post.Post
import kotlin.time.Instant

/** 返信をまとめた、1 つの会話 */
data class Talk(
    val id: String,
    val posts: List<Post>,
    /** コードへのコメントが指す場所。PR 全体へのコメントでは null */
    val place: TalkPlace? = null,
    val isResolved: Boolean = false,
    val canReply: Boolean = false,
    /** 解決済みにしたり、未解決に戻したりできる */
    val canResolve: Boolean = false,
) {
    val isUnresolved: Boolean get() = place != null && !isResolved

    /** 最後の書き込みの日時 */
    val updatedAt: Instant get() = posts.last().createdAt
}

/** コメントを付けたコード */
data class TalkPlace(
    /** 今の差分での場所。後の変更で行が無くなっていれば、ファイルだけを指す */
    val position: DiffPosition,
    /** 書いた時点の行番号。ファイル全体へのコメントでは null */
    val lines: IntRange?,
    /** 書いた時点の行 */
    val code: List<String>,
) {
    val label: String
        get() {
            val name = position.path.substringAfterLast('/')
            return when {
                lines == null -> name
                lines.first == lines.last -> "$name:${lines.first}"
                else -> "$name:${lines.first}–${lines.last}"
            }
        }
}
