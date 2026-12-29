package dev.clomie.octavo.core.task

import dev.clomie.octavo.core.github.GitHubException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** [reads] を並べて読み、先に読めたものから見せる。どれかを読めなくても、ほかは最後まで読んでから失敗にする */
suspend fun readTogether(vararg reads: suspend () -> Unit) = readTogether(reads.asList())

suspend fun readTogether(reads: List<suspend () -> Unit>) {
    val failures = coroutineScope { reads.map { read -> async { failureOf(read) } }.awaitAll() }
    failures.firstNotNullOfOrNull { it }?.let { throw it }
}

private suspend fun failureOf(read: suspend () -> Unit): GitHubException? =
    try {
        read()
        null
    } catch (e: GitHubException) {
        e
    }
