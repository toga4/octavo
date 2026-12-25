package dev.clomie.octavo.core.actions

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** ジョブが公開を始める前に、承認か、決めた時間が経つのを待っている environment */
data class Gate(
    val environmentId: Long,
    val environment: String,
    /** 承認できる人とチームの名前。承認が要らなければ空 */
    val reviewers: List<String>,
    /** 利用者が、承認か却下をできる */
    val canReview: Boolean,
    /** 待つ時間が終わる時刻。時間を待っていなければ null */
    val opensAt: Instant?,
)

/** 何を待っているかを伝える文。待っているものを GitHub が返さなければ null */
fun List<Gate>.toLabel(): String? {
    if (isEmpty()) return null
    val names = joinToString("・") { it.environment }
    return if (any { it.reviewers.isNotEmpty() }) "$names の承認待ち" else "$names の公開待ち"
}

/** REST API の、待っている environment */
@Serializable
internal class GateNode(
    private val environment: EnvironmentNode,
    /** 待つ分数 */
    @SerialName("wait_timer") private val waitMinutes: Int = 0,
    @SerialName("wait_timer_started_at") private val waitsSince: Instant? = null,
    @SerialName("current_user_can_approve") private val canApprove: Boolean = false,
    private val reviewers: List<ReviewerNode> = emptyList(),
) {
    fun toGate() =
        Gate(
            environmentId = environment.id,
            environment = environment.name,
            reviewers = reviewers.mapNotNull { it.reviewer?.label },
            canReview = canApprove && reviewers.isNotEmpty(),
            opensAt = waitsSince?.takeIf { waitMinutes > 0 }?.plus(waitMinutes.minutes),
        )
}

@Serializable
internal class EnvironmentNode(
    val id: Long,
    val name: String,
)

@Serializable
internal class ReviewerNode(
    val reviewer: ReviewerName? = null,
)

/** 人は `login` を、チームは `slug` を持つ */
@Serializable
internal class ReviewerName(
    private val login: String? = null,
    private val slug: String? = null,
) {
    val label: String? get() = login ?: slug
}
