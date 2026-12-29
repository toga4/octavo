package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.GitHubException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalCoroutinesApi::class)
class CheckedRowTest {
    /** 渡した順の、行の id と、途中までの結果かどうか */
    private val read = mutableListOf<Map<String, Boolean>>()
    private val rest = mapOf("b" to CompletableDeferred<Unit>(), "c" to CompletableDeferred())

    /** チェックの続きを読んでいる間も、すべての行を見せる。続きは、読み終えた行から見せる */
    @Test
    fun showsEveryRowBeforeRestOfChecks() =
        runTest {
            launch { rows().read(known = emptySet()) { read += it } }
            runCurrent()
            assertEquals(listOf(mapOf("a" to false, "b" to true, "c" to true)), read)

            rest.getValue("c").complete(Unit)
            runCurrent()
            assertEquals(mapOf("c" to false), read.last())

            rest.getValue("b").complete(Unit)
            runCurrent()
            assertEquals(mapOf("b" to false), read.last())
        }

    /** 前に読んだ結果を見せている行は、途中までの結果に戻さない */
    @Test
    fun keepsKnownRowUntilEveryCheckIsRead() =
        runTest {
            launch { rows().read(known = setOf("a", "b")) { read += it } }
            runCurrent()
            assertEquals(listOf(mapOf("a" to false, "c" to true)), read)

            rest.values.forEach { it.complete(Unit) }
            runCurrent()
            assertEquals(
                setOf("a", "b", "c"),
                read.flatMap { it.filterValues { isPartial -> !isPartial }.keys }.toSet(),
            )
        }

    /** 1 つの行の続きを読めなくても、ほかの行は最後まで読む */
    @Test
    fun readsOtherRowsWhenOneFails() =
        runTest {
            val result = async { assertFailsWith<GitHubException> { rows().read(known = emptySet()) { read += it } } }
            runCurrent()
            rest.getValue("b").completeExceptionally(GitHubException.TooManyRequests())
            runCurrent()
            rest.getValue("c").complete(Unit)

            val _ = result.await()
            assertEquals(mapOf("c" to false), read.last())
        }

    private fun rows() =
        listOf("a", "b", "c").map { id ->
            CheckedRow(
                id,
                CheckSummary(emptyList(), running = 0, passed = 1, isPartial = id in rest),
                readAllChecks = {
                    rest[id]?.await()
                    emptyList<CheckNode>()
                },
                toStatus = { it.isPartial },
            )
        }
}
