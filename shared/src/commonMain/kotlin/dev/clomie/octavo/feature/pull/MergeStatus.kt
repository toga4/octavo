package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.CheckResults
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.relation.RelatedPull

/** Open の PR を、見ている人がマージできるか */
data class MergeStatus(
    /** マージできない理由。空なら、マージできる */
    val blockers: List<MergeBlocker>,
    /** 見ている人が、[blockers] をすべて bypass できる */
    val canBypass: Boolean,
    /** 初めに選んでおく方法。merge queue が決めるときは null */
    val method: MergeMethod?,
    /** 選べる方法。merge queue が決めるときは空 */
    val methods: List<MergeMethod> = listOfNotNull(method),
    /** 予約していなくて、見ている人が予約もできないときは null */
    val autoMerge: AutoMerge? = null,
) {
    val isAllowed: Boolean get() = blockers.isEmpty()

    /** GitHub の答えが出ていない */
    val isChecking: Boolean get() = MergeBlocker.Checking in blockers
}

/** 条件がそろったときに GitHub がマージする予約 (auto-merge) */
data class AutoMerge(
    val isOn: Boolean,
    /** 見ている人が、予約するか、予約を取り消すことができる */
    val canChange: Boolean = true,
    /** 予約したときに選んだ方法。予約していなければ null */
    val method: MergeMethod? = null,
)

/** マージできない理由 */
sealed interface MergeBlocker {
    /** GitHub が、マージできるかを計算している途中 */
    data object Checking : MergeBlocker

    /** merge queue で順番を待っている */
    data object Queued : MergeBlocker

    data object Conflict : MergeBlocker

    /** stack の下にある PR が、マージできない */
    data class Downstack(
        val pulls: List<RelatedPull>,
    ) : MergeBlocker

    /** 必須のチェックの失敗 */
    data class FailedChecks(
        val names: List<String>,
    ) : MergeBlocker

    /** 必須のチェックのうち、終わっていないか、まだ始まっていないもの */
    data class WaitingChecks(
        val names: List<String>,
    ) : MergeBlocker

    data object ChangesRequested : MergeBlocker

    /** 承認が足りない。[given] が [required] に届いていれば、コードオーナーなど、決まった人の承認が足りない */
    data class Approvals(
        val given: Int,
        val required: Int,
    ) : MergeBlocker

    data class Conversations(
        val unresolved: PartialCount,
    ) : MergeBlocker

    /** base の最新の変更を取り込んでいない */
    data object Behind : MergeBlocker

    /** ルールが base のブランチの更新を禁止している */
    data class FrozenBase(
        val rules: List<String>,
    ) : MergeBlocker

    /** 個別の見せ方が無いルール */
    data class OtherRules(
        val rules: List<String>,
    ) : MergeBlocker

    /** GitHub が止めているが、理由を特定できない */
    data object Unexplained : MergeBlocker
}

/**
 * マージを止めている理由と、それを求める条件。
 *
 * [guards] は、ルールとは関係なく止まっていて bypass できないときは null、どの条件が求めているか分からないときは空にする。
 */
internal data class Hold(
    val blocker: MergeBlocker,
    val guards: List<BranchGuard>?,
)

/**
 * マージできるかの判定に使う、GitHub から読んだ事実。
 *
 * GitHub がマージできると答えた ([state]) ときだけ、マージできると見せる。
 * アプリが理由を見つけられなくても、GitHub が止めている PR を、押せるように見せない。
 */
internal class MergeFacts(
    /** GraphQL の `mergeStateStatus` */
    private val state: String,
    private val isInQueue: Boolean,
    private val reviews: Reviews,
    checks: List<CheckNode>,
    private val guards: List<BranchGuard>,
    methods: Methods,
    /** 一緒にマージする、stack の下にある PR */
    private val downstack: List<StackedPull> = emptyList(),
) {
    data class Reviews(
        /** GraphQL の `reviewDecision`。承認が要らなければ null */
        val decision: String?,
        /** 書き込み権限のある人の承認の数 */
        val approvals: Int,
        val unresolvedThreads: PartialCount,
    )

    data class Methods(
        /** リポジトリの設定が許す方法 */
        val allowed: Set<MergeMethod>,
        /** 見ている人が最後に使ったか、リポジトリの既定の方法 */
        val preferred: MergeMethod,
        /** base のブランチは merge queue を使い、方法は queue が決める */
        val isDecidedByQueue: Boolean,
    )

    private val isAllowed = mergeableIn(state) == true

    private val allowedMethods =
        guards.fold(methods.allowed) { allowed, guard -> allowed intersect guard.allowedMethods }

    /** 選べる方法。許された方法が 1 つも無ければ、bypass するときに使う、リポジトリの方法を返す。merge queue が決めるときは空 */
    val methods: List<MergeMethod> =
        if (methods.isDecidedByQueue) {
            emptyList()
        } else {
            allowedMethods.ifEmpty { methods.allowed }.ifEmpty { setOf(methods.preferred) }.sorted()
        }

    /** 初めに選んでおく方法。merge queue が決めるときは null */
    val method: MergeMethod? = methods.preferred.takeIf { it in this.methods } ?: this.methods.firstOrNull()

    /** base のブランチの更新を、ルールが禁止している */
    val isBaseFrozen: Boolean = !isAllowed && guards.any { it.forbidsUpdate }

    /** マージを止めている理由。無ければ、マージできる */
    fun holds(): List<Hold> =
        when {
            isInQueue -> {
                listOf(Hold(MergeBlocker.Queued, null))
            }

            mergeableIn(state) == null || downstack.any { it.canMerge == null } -> {
                listOf(
                    Hold(MergeBlocker.Checking, null),
                )
            }

            isAllowed -> {
                listOfNotNull(downstack.toHold(), methodHold())
            }

            else -> {
                knownHolds().ifEmpty { listOf(otherHold()) }
            }
        }

    private fun knownHolds(): List<Hold> =
        listOfNotNull(
            downstack.toHold(),
            Hold(MergeBlocker.Conflict, null).takeIf { state == "DIRTY" },
            failedChecksHold(),
            waitingChecksHold(),
            reviewHold(),
            conversationHold(),
            Hold(MergeBlocker.Behind, guards.filter { it.requiresLatestBase }).takeIf { state == "BEHIND" },
            holdOf({ it.forbidsUpdate }, MergeBlocker::FrozenBase),
            methodHold(),
        )

    private val latestChecks = CheckResults.of(checks).latest

    private fun failedChecksHold(): Hold? {
        // 取り消した必須のチェックも、やり直すまでマージできない
        val names = (requiredChecks(CheckNode.Result.Failed) + requiredChecks(CheckNode.Result.Cancelled)).distinct()
        return checksHold(names, MergeBlocker.FailedChecks(names))
    }

    /** まだ報告の無い必須のチェックは、ルールが決めた名前からしか分からない */
    private fun waitingChecksHold(): Hold? {
        val missing = guards.flatMap { it.requiredChecks } - latestChecks.map { it.label }.toSet()
        val names = (requiredChecks(CheckNode.Result.Running) + missing).distinct()
        return checksHold(names, MergeBlocker.WaitingChecks(names))
    }

    private fun requiredChecks(result: CheckNode.Result): List<String> =
        latestChecks.filter { it.isRequired && it.result == result }.map { it.label }.distinct()

    private fun checksHold(
        names: List<String>,
        blocker: MergeBlocker,
    ): Hold? {
        if (names.isEmpty()) return null
        // 名前の決まりが無い必須のチェックは、ワークフローを必須にするルールが求めている
        val unnamed = names - guards.flatMap { it.requiredChecks }.toSet()
        val sources =
            guards.filter { guard ->
                names.any { it in guard.requiredChecks } || (unnamed.isNotEmpty() && guard.requiresWorkflows)
            }
        val isEveryNameExplained = unnamed.isEmpty() || sources.any { it.requiresWorkflows }
        return Hold(blocker, if (isEveryNameExplained) sources else emptyList())
    }

    private fun reviewHold(): Hold? {
        val required = guards.maxOfOrNull { it.requiredApprovals } ?: 0
        val sources = guards.filter { it.requiredApprovals > reviews.approvals || it.limitsApprovers }
        return when (reviews.decision) {
            "CHANGES_REQUESTED" -> {
                Hold(MergeBlocker.ChangesRequested, guards.filter { it.requiredApprovals > 0 || it.limitsApprovers })
            }

            "REVIEW_REQUIRED" -> {
                Hold(MergeBlocker.Approvals(reviews.approvals, required), sources)
            }

            else -> {
                null
            }
        }
    }

    private fun conversationHold(): Hold? {
        if (reviews.unresolvedThreads.value == 0) return null
        val sources = guards.filter { it.requiresResolution }
        return if (sources.isEmpty()) null else Hold(MergeBlocker.Conversations(reviews.unresolvedThreads), sources)
    }

    /** リポジトリとルールが許す方法に、共通のものが無い。GitHub の判定には、この理由だけが入っていない */
    private fun methodHold(): Hold? =
        if (method != null && allowedMethods.isEmpty()) holdOf({ it.limitsMethods }, MergeBlocker::OtherRules) else null

    /** 個別の見せ方が無いルールは、満たしているかが GitHub から分からないため、ほかの理由が無いときだけ見せる */
    private fun otherHold(): Hold =
        holdOf({ it.hasOtherRules || it.requiresWorkflows }, MergeBlocker::OtherRules)
            ?: Hold(MergeBlocker.Unexplained, emptyList())

    private fun holdOf(
        isSource: (BranchGuard) -> Boolean,
        blocker: (rules: List<String>) -> MergeBlocker,
    ): Hold? {
        val sources = guards.filter(isSource)
        if (sources.isEmpty()) return null
        return Hold(blocker(sources.map { it.source.name }.distinct()), sources)
    }
}

private fun List<StackedPull>.toHold(): Hold? {
    val blocked = filter { it.canMerge == false }.map { it.pull }
    return if (blocked.isEmpty()) null else Hold(MergeBlocker.Downstack(blocked), null)
}

/** GraphQL の `mergeStateStatus` が [state] の PR を、マージできるか。GitHub の答えが出ていなければ null */
internal fun mergeableIn(state: String): Boolean? = if (state == "UNKNOWN") null else state in AllowedStates

/** UNSTABLE は、必須ではないチェックだけが失敗しているか、終わっていない */
private val AllowedStates = setOf("CLEAN", "HAS_HOOKS", "UNSTABLE")
