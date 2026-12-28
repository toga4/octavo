package dev.clomie.octavo.feature.inbox

import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.Titled
import dev.clomie.octavo.core.listing.OwnedRepository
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
    /** リポジトリの持ち主 */
    val owner: Actor,
    /** 届いた理由。GitHub の API の値のまま持つ */
    val reason: String,
    val isUnread: Boolean,
    val updatedAt: Instant,
) {
    internal val place get() = OwnedRepository(subject.repository, owner)
}

/** 通知が指すもの */
data class InboxSubject(
    val repository: RepositoryRef,
    val kind: SubjectKind,
    override val title: String,
    /** GitHub の API での番号。PR と Issue では、画面に見せる番号と同じである。番号の無い種類では null */
    val number: Long?,
    /** 開く場所 */
    override val url: String,
) : Titled

enum class SubjectKind(
    internal val label: String,
    /** 状態を読むまでと、状態の無い種類で見せるアイコン */
    internal val glyph: Glyph,
) {
    Pull("Pull request", Glyph.Open),
    Issue("Issue", Glyph.Issue),
    Release("Release", Glyph.Tag),
    Commit("Commit", Glyph.Commit),
    Discussion("Discussion", Glyph.Talk),
    Actions("Actions", Glyph.Play),
    Security("Security alert", Glyph.Warning),
    Invitation("Invitation", Glyph.Mail),

    /** アプリの知らない種類。GitHub が増やすことがある */
    Other("Notification", Glyph.Info),
}

/** 通知には無く、指すものから読む項目 */
class SubjectDetail(
    /** 状態を示すアイコンと色。状態が無ければ null */
    val look: ((OctavoColors) -> StateLook)? = null,
    /** 通知から決めた場所より、詳しい場所 */
    val url: String? = null,
)

/** GitHub の API の理由の、画面での名前。アプリの知らない理由は、そのまま見せる */
internal fun reasonLabel(reason: String): String = Reasons[reason] ?: reason

/** 自分への頼みごとなら、理由の画面での名前 */
internal fun requestLabel(reason: String): String? = if (reason in Requests) reasonLabel(reason) else null

private val Requests = setOf("review_requested", "mention", "team_mention", "assign", "approval_requested")

/** 自分への頼みごとを前に並べる */
private val Reasons =
    linkedMapOf(
        "review_requested" to "Review requested",
        "mention" to "Mentioned",
        "team_mention" to "Team mentioned",
        "assign" to "Assigned",
        "approval_requested" to "Approval requested",
        "author" to "Author",
        "comment" to "Commented",
        "state_change" to "State changed",
        "manual" to "Subscribed manually",
        "subscribed" to "Subscribed",
        "ci_activity" to "CI activity",
        "agent_session_finished" to "Agent session finished",
        "invitation" to "Invitation",
        "security_alert" to "Security alert",
        "security_advisory_credit" to "Security advisory credit",
        "member_feature_requested" to "Feature requested",
    )

/** 絞り込みに並べる順。知らない理由は、最後に置く */
internal fun Collection<String>.inReasonOrder(): List<String> {
    val order = Reasons.keys.toList()
    return sortedBy { reason -> order.indexOf(reason).takeIf { it >= 0 } ?: order.size }
}
