package dev.clomie.octavo.feature.inbox

import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.timeline.LatestEvent
import kotlin.time.Instant

/** 完了にしていない通知。新しいものから順に並ぶ */
data class Inbox(
    val items: List<InboxItem>,
    /** 多すぎるため、古いものを省いた */
    val isCut: Boolean = false,
)

/** 1 件の通知。GitHub は、同じ PR や Issue に届いたものを 1 件にまとめる */
data class InboxItem(
    val id: String,
    val subject: InboxSubject,
    /** 届いた理由。GitHub の API の値のまま持つ */
    val reason: String,
    val isUnread: Boolean,
    val updatedAt: Instant,
)

/** 通知が指すもの */
data class InboxSubject(
    val repository: RepositoryRef,
    val kind: SubjectKind,
    val title: String,
    /** GitHub の API での番号。PR と Issue では、画面に見せる番号と同じである。番号の無い種類では null */
    val number: Long?,
    /** 開く場所 */
    val url: String,
)

enum class SubjectKind(
    internal val label: String,
    /** 状態を読むまでと、状態の無い種類で見せるアイコン */
    internal val glyph: Glyph,
) {
    Pull("PR", Glyph.Open),
    Issue("Issue", Glyph.Issue),
    Release("リリース", Glyph.Tag),
    Commit("コミット", Glyph.Commit),
    Discussion("ディスカッション", Glyph.Talk),
    Actions("Actions", Glyph.Play),
    Security("セキュリティ", Glyph.Warning),
    Invitation("招待", Glyph.Mail),

    /** アプリの知らない種類。GitHub が増やすことがある */
    Other("通知", Glyph.Info),
}

/** 通知には無く、指すものから読む項目 */
class SubjectDetail(
    /** 状態を示すアイコンと色。状態が無ければ null */
    val look: ((OctavoColors) -> StateLook)? = null,
    /** 通知から決めた場所より、詳しい場所 */
    val url: String? = null,
    /** 通知が届いたきっかけ */
    val latest: LatestEvent? = null,
)

/** GitHub の API の理由の、画面での名前。アプリの知らない理由は、そのまま見せる */
internal fun reasonLabel(reason: String): String = Reasons[reason] ?: reason

/** 自分への頼みごとなら、理由の画面での名前 */
internal fun requestLabel(reason: String): String? = if (reason in Requests) reasonLabel(reason) else null

private val Requests = setOf("review_requested", "mention", "team_mention", "assign", "approval_requested")

/** 自分への頼みごとを前に並べる */
private val Reasons =
    linkedMapOf(
        "review_requested" to "レビュー依頼",
        "mention" to "メンション",
        "team_mention" to "チームへのメンション",
        "assign" to "割り当て",
        "approval_requested" to "デプロイの承認",
        "author" to "自分が作った",
        "comment" to "コメントした",
        "state_change" to "状態を変えた",
        "manual" to "購読",
        "subscribed" to "リポジトリの購読",
        "ci_activity" to "Actions の結果",
        "agent_session_finished" to "Copilot の終了",
        "invitation" to "招待",
        "security_alert" to "脆弱性の警告",
        "security_advisory_credit" to "脆弱性の報告",
        "member_feature_requested" to "機能の申請",
    )

/** 絞り込みに並べる順。知らない理由は、最後に置く */
internal fun Collection<String>.inReasonOrder(): List<String> {
    val order = Reasons.keys.toList()
    return sortedBy { reason -> order.indexOf(reason).takeIf { it >= 0 } ?: order.size }
}
