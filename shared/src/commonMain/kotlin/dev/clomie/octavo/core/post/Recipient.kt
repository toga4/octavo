package dev.clomie.octavo.core.post

/** 書いた文を送る先 */
sealed interface Recipient {
    /** PR か Issue の全体 */
    data object Whole : Recipient

    /** コードへのコメントの会話 [id] への返信 */
    data class Thread(
        val id: String,
    ) : Recipient
}
