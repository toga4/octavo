package dev.clomie.octavo.core.discussion

import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.StateLook

enum class CloseReason(
    internal val code: String,
) {
    Resolved("RESOLVED"),
    Outdated("OUTDATED"),
    Duplicate("DUPLICATE"),
    ;

    companion object {
        /** 理由を付けられるようになる前に閉じたものは、解決したものとして見せる */
        fun of(code: String?): CloseReason = entries.find { it.code == code } ?: Resolved
    }
}

/** 開いているか、どう閉じたか */
data class DiscussionStatus(
    /** 開いていれば null */
    val closedAs: CloseReason?,
    /** 答えが選ばれている */
    val isAnswered: Boolean,
    /** コメントを、答えに選べる */
    val isAnswerable: Boolean,
) {
    /** 閉じた理由を、答えの有無より先に見せる */
    fun look(colors: OctavoColors): StateLook =
        when (closedAs) {
            CloseReason.Resolved -> StateLook("Resolved", Glyph.Check, colors.subtle)
            CloseReason.Outdated -> StateLook("Outdated", Glyph.Clock, colors.subtle)
            CloseReason.Duplicate -> StateLook("Duplicate", Glyph.Copy, colors.subtle)
            null if isAnswered -> StateLook("Answered", Glyph.Check, colors.done)
            null if isAnswerable -> StateLook("Unanswered", Glyph.Talk, colors.added)
            null -> StateLook("Open", Glyph.Talk, colors.added)
        }
}
