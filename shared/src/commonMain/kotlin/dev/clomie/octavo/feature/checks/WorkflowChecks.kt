package dev.clomie.octavo.feature.checks

import dev.clomie.octavo.core.checks.Check
import dev.clomie.octavo.core.checks.Checks

/** 同じワークフローの、最新の結果 */
internal class WorkflowChecks(
    /** GitHub Actions ではないチェックでは null */
    val name: String?,
    val failed: List<Check>,
    val running: List<Check>,
    val passed: List<Check>,
    val skipped: List<Check>,
    val cancelled: List<Check>,
) {
    /** 成功せずに終わった結果 */
    val unsuccessful: List<Check> get() = failed + cancelled

    /** 対処の要らない結果。初めは数だけを見せる */
    val finished: List<Check> get() = passed + skipped

    /** 並べる順。失敗のあるもの、取り消し、実行中、成功、すべてスキップの順にする */
    val order: Int get() = listOf(failed, cancelled, running, passed, skipped).indexOfFirst { it.isNotEmpty() }
}

/** 最新の結果を、ワークフローごとにまとめる。GitHub Actions ではないものは、同じ状態の中で最後に置く */
internal fun Checks.byWorkflow(): List<WorkflowChecks> =
    (unsuccessful + running + passed + skipped)
        .map { it.workflow }
        .distinct()
        .map { name ->
            fun List<Check>.own() = filter { it.workflow == name }
            WorkflowChecks(name, failed.own(), running.own(), passed.own(), skipped.own(), cancelled.own())
        }.sortedWith(compareBy({ it.order }, { it.name == null }, { it.name }))
