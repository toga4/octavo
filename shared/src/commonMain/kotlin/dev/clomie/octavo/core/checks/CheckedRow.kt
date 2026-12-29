package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.task.readTogether

/** 一覧の 1 行のうち、CI の結果を含む [T] */
class CheckedRow<T>(
    val id: String,
    /** 1 ページ目のチェックだけで数えた結果 */
    private val firstChecks: CheckSummary,
    private val readAllChecks: suspend () -> List<CheckNode>,
    private val toStatus: (CheckSummary) -> T,
) {
    internal val hasMoreChecks: Boolean get() = firstChecks.isPartial

    internal fun first(): T = toStatus(firstChecks)

    internal suspend fun complete(): T = toStatus(CheckSummary.of(readAllChecks()))
}

/**
 * 行の id ごとの [T] を、読めたものから [onRead] に渡す。
 *
 * チェックが 1 ページに収まらない行は、ほかの行を待たせないように、1 ページ目だけの結果を先に渡し、続きを読み終えてから渡し直す。
 * [known] の行は、前に読んだ結果を見せている。途中の結果に戻さないように、続きを読み終えてから渡す。
 */
suspend fun <T> List<CheckedRow<T>>.read(
    known: Set<String>,
    onRead: (Map<String, T>) -> Unit,
) {
    onRead(filterNot { it.hasMoreChecks && it.id in known }.associate { it.id to it.first() })
    readTogether(filter { it.hasMoreChecks }.map { row -> suspend { onRead(mapOf(row.id to row.complete())) } })
}
