package dev.clomie.octavo.core.item

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class ItemControlEditorTest : ViewModelTest() {
    private val shown = MutableStateFlow<ItemControls?>(null)
    private val progress = MutableStateFlow(Progress())
    private val sent = mutableListOf<String>()

    @Test
    fun setsSubscription() =
        runTest {
            val editor = editor()

            editor.perform("item", ItemControlAction.SetSubscribed(true))
            assertEquals(true, shown.value?.isSubscribed)
            editor.perform("item", ItemControlAction.SetSubscribed(false))
            assertEquals(false, shown.value?.isSubscribed)

            waitForSent(2)
            assertContains(sent[0], """"input":{"subscribableId":"item","state":"SUBSCRIBED"}""")
            assertContains(sent[1], """"input":{"subscribableId":"item","state":"UNSUBSCRIBED"}""")
        }

    @Test
    fun locksWithReason() =
        runTest {
            val editor = editor()

            editor.perform("item", ItemControlAction.Lock(LockReason.TooHeated))
            assertEquals(ItemControls(isLocked = true, lockReason = LockReason.TooHeated), shown.value)
            editor.perform("item", ItemControlAction.Unlock)
            assertEquals(ItemControls(), shown.value)
            editor.perform("item", ItemControlAction.Lock(reason = null))
            assertEquals(ItemControls(isLocked = true), shown.value)

            waitForSent(3)
            assertContains(sent[0], """"input":{"lockableId":"item","lockReason":"TOO_HEATED"}""")
            assertContains(sent[1], "unlockLockable(input")
            assertContains(sent[2], """"input":{"lockableId":"item"}""")
        }

    @Test
    fun pins() =
        runTest {
            val editor = editor()

            editor.perform("item", ItemControlAction.SetPinned(true))
            assertEquals(true, shown.value?.isPinned)
            editor.perform("item", ItemControlAction.SetPinned(false))
            assertEquals(false, shown.value?.isPinned)

            waitForSent(2)
            assertContains(sent[0], "pinIssue(input")
            assertContains(sent[1], "unpinIssue(input")
        }

    private suspend fun waitForSent(count: Int) {
        val _ = progress.first { sent.size == count && it == Progress() }
    }

    private suspend fun TestScope.editor(): ItemControlEditor<ItemControls> {
        val gitHub =
            fakeGitHub { request ->
                sent += request
                """{"data": {}}"""
            }
        val tasks = TaskRunner(this) { progress.value = it }
        val changes = InstantChanges(tasks, load = { ItemControls() }) { shown.value = it }
        changes.reload()
        return ItemControlEditor(ItemControlApi(gitHub), changes, edit = { controls, change -> change(controls) })
    }
}
