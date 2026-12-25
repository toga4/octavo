package dev.clomie.octavo.core.task

import dev.clomie.octavo.core.github.GitHubException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

/**
 * 何か所かで使う同じ答えを、1 回だけ読む。
 *
 * 読めなかったときは、待っていたすべての所に失敗を渡し、次に要るときに読み直す。
 * [scope] は、中で始めた処理の失敗で止まらないもの (SupervisorJob を持つもの) を渡す。
 */
class SharedRead<T>(
    private val scope: CoroutineScope,
    private val read: suspend () -> T,
) {
    private var reading: Deferred<T>? = null

    suspend fun get(): T {
        val current = reading ?: scope.async { read() }.also { reading = it }
        try {
            return current.await()
        } catch (e: GitHubException) {
            if (reading === current) reading = null
            throw e
        }
    }
}
