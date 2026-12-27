package dev.clomie.octavo.core.settings

import dev.clomie.octavo.core.design.Glyph
import kotlinx.serialization.Serializable

/** 通知の行を、左右へ滑らせたときに起きること */
@Serializable
data class InboxSwipes(
    val right: Triage = Triage.MarkRead,
    val left: Triage = Triage.Finish,
)

/** 通知の片付け方 */
enum class Triage(
    val label: String,
    val glyph: Glyph,
) {
    MarkRead("Mark as read", Glyph.MailOpen),

    /** 完了にして、一覧から消す */
    Finish("Done", Glyph.Check),

    /** 購読をやめて、一覧から消す */
    Unsubscribe("Unsubscribe", Glyph.BellOff),
}
