package dev.clomie.octavo.core.post

import dev.clomie.octavo.core.github.DeletableComment
import dev.clomie.octavo.core.markdown.tasks
import dev.clomie.octavo.core.markdown.toggleTask
import dev.clomie.octavo.core.reaction.ReactionKind

/**
 * 文のチェックボックスとリアクションを変え、コメントを消す。GitHub の応答は待たない。
 *
 * [find] は、今見せている文を ID で探す。
 * [change] は、ID の文を変えて見せてから、変更を送る。変えた結果が null なら、その文を見せない。
 */
class PostChanger(
    private val api: SourceApi,
    private val find: (id: String) -> Post?,
    private val change: (id: String, change: (Post) -> Post?, send: suspend () -> Unit) -> Unit,
) {
    /** [post] の [index] 番目のチェックボックスを切り替える */
    fun toggleTask(
        post: Post,
        index: Int,
    ) {
        val body = post.editableBody ?: return
        // 画面が描き直す前に続けて押すと、[post] は前に押す前の内容のままになる
        val shown = find(post.id)?.body?.tasks() ?: return
        change(post.id, { it.copy(body = it.body.toggleTask(shown, index)) }) { api.toggleTask(body, shown, index) }
    }

    /** 文 [id] に、自分の [kind] を付けるか、外す */
    fun setReaction(
        id: String,
        kind: ReactionKind,
        isOn: Boolean,
    ) = change(id, { it.copy(reactions = it.reactions.set(kind, isOn)) }) { api.setReaction(id, kind, isOn) }

    fun delete(comment: DeletableComment) = change(comment.id, { null }) { api.delete(comment) }
}
