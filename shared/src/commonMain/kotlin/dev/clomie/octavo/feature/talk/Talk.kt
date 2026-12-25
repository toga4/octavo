package dev.clomie.octavo.feature.talk

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.reaction.Reactions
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
}

data class Post(
    val author: Actor,
    val createdAt: Instant,
    val body: List<MarkdownBlock>,
    val reactions: Reactions,
    /** 本文を変えられないときは null */
    val editableBody: EditableBody? = null,
    /** 送っていないレビューに入っていて、自分にだけ見えるコメント */
    val isPending: Boolean = false,
)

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
