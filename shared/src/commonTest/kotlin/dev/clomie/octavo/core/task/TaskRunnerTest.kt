package dev.clomie.octavo.core.task

import dev.clomie.octavo.core.github.GitHubException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class TaskRunnerTest {
    private var progress = Progress()
    private val done = mutableListOf<String>()

    @Test
    fun doesNotRepeatLoading() =
        runTest {
            val runner = runner()
            val first = CompletableDeferred<Unit>()
            runner.load(isShown = false) { first.await() }
            assertEquals(Progress(), progress)

            // 利用者が頼んだら、始めてある読み込みの進行を見せる
            runner.load(isShown = true) { done += "second" }
            assertEquals(Progress(isLoading = true), progress)

            first.complete(Unit)
            assertEquals(Progress(), progress)
            assertEquals(emptyList(), done)
        }

    @Test
    fun discardsLoadingStartedBeforeChange() =
        runTest {
            val runner = runner()
            val response = CompletableDeferred<Unit>()
            runner.load(isShown = true) {
                response.await()
                done += "stale"
            }

            runner.change { done += "change" }
            response.complete(Unit)

            assertEquals(listOf("change"), done)
            assertEquals(Progress(), progress)
        }

    /** 別の所での変更を見せるため、途中の読み込みをやめて読み直す */
    @Test
    fun reloadsInsteadOfStaleLoading() =
        runTest {
            val runner = runner()
            val response = CompletableDeferred<Unit>()
            runner.load(isShown = true) {
                response.await()
                done += "stale"
            }

            runner.reload { done += "reload" }
            response.complete(Unit)

            assertEquals(listOf("reload"), done)
            assertEquals(Progress(), progress)
        }

    @Test
    fun reloadsAfterRunningChange() =
        runTest {
            val runner = runner()
            val sent = CompletableDeferred<Unit>()
            runner.change {
                sent.await()
                done += "change"
            }

            runner.reload { done += "reload" }
            assertEquals(emptyList(), done)
            sent.complete(Unit)

            assertEquals(listOf("change", "reload"), done)
        }

    @Test
    fun ignoresEverythingWhileChanging() =
        runTest {
            val runner = runner()
            val sent = CompletableDeferred<Unit>()
            runner.change { sent.await() }

            runner.change { done += "twice" }
            runner.load(isShown = true) { done += "load" }
            assertEquals(Progress(isChanging = true), progress)

            sent.complete(Unit)
            assertEquals(Progress(), progress)
            assertEquals(emptyList(), done)
        }

    @Test
    fun sendsChangesInOrder() =
        runTest {
            val runner = runner()
            val first = CompletableDeferred<Unit>()
            val second = CompletableDeferred<Unit>()
            runner.changeInOrder {
                first.await()
                done += "first"
                throw GitHubException.Refused("refused")
            }
            runner.changeInOrder {
                done += "second"
                second.await()
            }
            assertEquals(emptyList(), done)

            // 前の変更が失敗しても、続きを送り、失敗を見せたままにする
            first.complete(Unit)
            assertEquals(listOf("first", "second"), done)
            assertEquals(Progress(isChanging = true, error = "refused"), progress)

            second.complete(Unit)
            assertEquals(Progress(error = "refused"), progress)
        }

    @Test
    fun finishesChangesAfterScreenIsClosed() =
        runTest {
            val screen = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
            val runner = TaskRunner(screen) {}
            val sent = CompletableDeferred<Unit>()
            runner.change {
                sent.await()
                done += "change"
            }
            runner.runAlongside {
                sent.await()
                done += "alongside"
            }

            screen.cancel()
            sent.complete(Unit)

            assertEquals(listOf("change", "alongside"), done)
        }

    @Test
    fun abandonsLoadingWhenScreenIsClosed() =
        runTest {
            val screen = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
            val response = CompletableDeferred<Unit>()
            TaskRunner(screen) {}.load(isShown = true) {
                response.await()
                done += "load"
            }

            screen.cancel()
            response.complete(Unit)

            assertEquals(emptyList(), done)
        }

    @Test
    fun showsErrorUntilNextTask() =
        runTest {
            val runner = runner()

            runner.runAlongside { throw GitHubException.Refused("not found") }
            assertEquals(Progress(error = "not found"), progress)

            runner.runAlongside {}
            assertEquals(Progress(), progress)
        }

    @Test
    fun showsLoadingErrorUntilReload() =
        runTest {
            val runner = runner()

            runner.load(isShown = true) { throw GitHubException.Refused("not found") }
            runner.runAlongside {}
            assertEquals(Progress(error = "not found"), progress)

            runner.load(isShown = true) {}
            assertEquals(Progress(), progress)
        }

    @Test
    fun readsAlongsideWithoutProgressAndWithoutBlockingOthers() =
        runTest {
            val runner = runner()
            val slow = CompletableDeferred<Unit>()
            runner.readAlongside({ done += "failed" }) {
                slow.await()
                done += "slow"
            }

            runner.load(isShown = false) { done += "load" }
            runner.change { done += "change" }

            assertEquals(listOf("load", "change"), done)
            assertEquals(Progress(), progress)
            // 変更も、並べて読んでいるものをやめない
            slow.complete(Unit)
            assertEquals(listOf("load", "change", "slow"), done)
        }

    @Test
    fun passesGitHubFailureOfReadAlongsideToCaller() =
        runTest {
            val runner = runner()

            runner.readAlongside({ done += it.message }) { throw GitHubException.Refused("expired") }

            assertEquals(listOf("expired"), done)
            // 画面の失敗にはしない
            assertEquals(Progress(), progress)
        }

    @Test
    fun abandonsReadAlongsideWhenScreenIsClosed() =
        runTest {
            val screen = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
            val response = CompletableDeferred<Unit>()
            TaskRunner(screen) {}.readAlongside({ done += "failed" }) {
                response.await()
                done += "read"
            }

            screen.cancel()
            response.complete(Unit)

            assertEquals(emptyList(), done)
        }

    @Test
    fun showsStorageError() =
        runTest {
            runner().runAlongside { throw IOException("disk full") }

            assertEquals(Progress(error = "Can't save to this device"), progress)
        }

    private fun TestScope.runner() =
        TaskRunner(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))) {
            progress = it
        }
}
