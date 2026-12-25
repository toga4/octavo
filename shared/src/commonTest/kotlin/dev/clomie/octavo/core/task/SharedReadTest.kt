package dev.clomie.octavo.core.task

import dev.clomie.octavo.core.github.GitHubException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalCoroutinesApi::class)
class SharedReadTest {
    @Test
    fun readsOnceForEveryone() =
        runTest {
            var count = 0
            val answer = CompletableDeferred<Unit>()
            supervisorScope {
                val shared =
                    SharedRead(this) {
                        answer.await()
                        ++count
                    }
                val readers = List(3) { async { shared.get() } }
                runCurrent()
                answer.complete(Unit)

                assertEquals(listOf(1, 1, 1), readers.awaitAll())
                assertEquals(1, shared.get())
            }
        }

    @Test
    fun readsAgainAfterFailure() =
        runTest {
            var count = 0
            supervisorScope {
                val shared = SharedRead(this) { if (++count == 1) throw GitHubException.SignedOut() else count }

                val _ = assertFailsWith<GitHubException> { shared.get() }
                assertEquals(2, shared.get())
            }
        }
}
