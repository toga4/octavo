package dev.clomie.octavo.core.post

import dev.clomie.octavo.core.github.EditableBody

/** 書いた文を送る先 */
sealed interface Recipient {
    /** 新しいコメント */
    sealed interface NewPost : Recipient

    /** PR か Issue の全体 */
    data object Whole : NewPost

    /** コードへのコメントの会話 [id] への返信 */
    data class Thread(
        val id: String,
    ) : NewPost

    /** GitHub にある文 [body] の書き換え */
    data class Source(
        val body: EditableBody,
    ) : Recipient
}
