package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.task.readTogether

/** CI の結果を含む [T]。一覧の 1 行や、リポジトリの概要の最新のコミットに使う */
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

    /** [T] を [onRead] に渡す。1 行だけを、一覧の [read] と同じ順で読む。[isKnown] なら、前に読んだ結果を見せている */
    suspend fun read(
        isKnown: Boolean,
        onRead: (T) -> Unit,
    ) = listOf(this).read(known = if (isKnown) setOf(id) else emptySet()) { it.values.forEach(onRead) }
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
