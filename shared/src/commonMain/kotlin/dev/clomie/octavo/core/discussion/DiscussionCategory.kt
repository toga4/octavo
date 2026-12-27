package dev.clomie.octavo.core.discussion

import dev.clomie.octavo.core.pick.Choice

/** Discussion のカテゴリ */
data class DiscussionCategory(
    val id: String,
    val name: String,
    /** 名前の前に付ける絵文字 */
    val emoji: String,
    /** コメントを、答えに選べる */
    val isAnswerable: Boolean,
) : Choice {
    override val key: String get() = id

    override fun matches(word: String): Boolean = name.contains(word, ignoreCase = true)
}
