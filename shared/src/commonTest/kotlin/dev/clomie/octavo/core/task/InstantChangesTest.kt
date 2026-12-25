package dev.clomie.octavo.core.task

import dev.clomie.octavo.core.github.GitHubException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class InstantChangesTest {
    private var progress = Progress()
    private var shown = emptySet<String>()

    /** GitHub にある内容。null なら、接続できない */
    private var remote: Set<String>? = setOf("a")

    @Test
    fun showsBeforeSending() =
        runTest {
            val changes = changes()
            val sent = CompletableDeferred<Unit>()

            changes.perform({ it + "b" }) { sent.await() }
            assertEquals(setOf("a", "b"), shown)

            sent.complete(Unit)
            assertEquals(setOf("a", "b"), shown)
            assertEquals(Progress(), progress)
        }

    /** 同じ所を続けて変え、どれも送れなかったときに、初めの状態へ戻す */
    @Test
    fun returnsToStartWhenRepeatedChangesFail() =
        runTest {
            val changes = changes()
            val sent = CompletableDeferred<Unit>()
            remote = null

            changes.perform({ it - "a" }) { sent.await().also { refuse() } }
            changes.perform({ it + "a" }) { refuse() }
            changes.perform({ it - "a" }) { refuse() }
            assertEquals(emptySet(), shown)

            sent.complete(Unit)
            assertEquals(setOf("a"), shown)
        }

    /** 前の変更が失敗して読み直しても、まだ送っていない変更を見せ続ける */
    @Test
    fun keepsLaterChangeWhileReloading() =
        runTest {
            val changes = changes()
            val first = CompletableDeferred<Unit>()
            val second = CompletableDeferred<Unit>()
            changes.perform({ it + "b" }) { first.await().also { refuse() } }
            changes.perform({ it + "c" }) { second.await() }
            remote = setOf("a", "new")

            first.complete(Unit)
            assertEquals(setOf("a", "new", "c"), shown)

            second.complete(Unit)
            assertEquals(setOf("a", "new", "c"), shown)
            assertEquals(Progress(error = "refused"), progress)
        }

    /** GitHub が頼んだとおりに変えなければ、送った後に、GitHub にある内容を見せる */
    @Test
    fun showsWhatGitHubAccepted() =
        runTest {
            val changes = changes()
            val sent = CompletableDeferred<Unit>()

            changes.perform({ it + "ignored" }, reloadsAfter = true) { sent.await() }
            assertEquals(setOf("a", "ignored"), shown)

            sent.complete(Unit)
            assertEquals(setOf("a"), shown)
        }

    /** 送った後の読み直しだけが失敗したら、変更は残し、失敗を見せる */
    @Test
    fun keepsChangeWhenOnlyReloadFails() =
        runTest {
            val changes = changes()

            changes.perform({ it + "b" }, reloadsAfter = true) { remote = null }

            assertEquals(setOf("a", "b"), shown)
            assertEquals(Progress(error = "offline"), progress)
        }

    private fun refuse(): Unit = throw GitHubException.Refused("refused")

    private suspend fun TestScope.changes(): InstantChanges<Set<String>> {
        val runner = TaskRunner(CoroutineScope(UnconfinedTestDispatcher(testScheduler))) { progress = it }
        return InstantChanges(runner, load = { remote ?: throw GitHubException.Refused("offline") }) { shown = it }
            .also { it.reload() }
    }
}
