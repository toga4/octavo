package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedPull
import dev.clomie.octavo.core.relation.RelationApi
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
import kotlin.test.assertNull

class RelationEditorTest : ViewModelTest() {
    private val other = RelatedIssue("other", IssueRef("toga4", "octavo", 5), "別の Issue", IssueStatus.Basic.first())
    private val pull = RelatedPull("pull", PullRequestRef("toga4", "octavo", 42), "行を直す", PullState.Open)

    private val shown = MutableStateFlow<Issue?>(null)
    private val progress = MutableStateFlow(Progress())
    private val sent = mutableListOf<String>()

    /** 親を外すときは、親の側から sub-issue を外す */
    @Test
    fun setsParent() =
        runTest {
            val editor = editor()

            editor.perform(shown.value!!, IssueAction.SetParent(other))
            assertEquals(other, shown.value?.parent)
            editor.perform(shown.value!!, IssueAction.SetParent(null))
            assertNull(shown.value?.parent)

            waitForSent(2)
            assertContains(sent[0], "addSubIssue(input")
            assertContains(sent[0], """"input":{"issueId":"other","subIssueId":"issue","replaceParent":true}""")
            assertContains(sent[1], "removeSubIssue(input")
            assertContains(sent[1], """"input":{"issueId":"other","subIssueId":"issue"}""")
        }

    @Test
    fun setsSubIssue() =
        runTest {
            val editor = editor()

            editor.perform(shown.value!!, IssueAction.SetSubIssue(other, isOn = true))
            assertEquals(listOf("child", "other"), shown.value?.subIssues?.map { it.id })
            editor.perform(shown.value!!, IssueAction.SetSubIssue(other, isOn = false))
            assertEquals(listOf("child"), shown.value?.subIssues?.map { it.id })

            waitForSent(2)
            assertContains(sent[0], """"input":{"issueId":"issue","subIssueId":"other"}""")
            assertContains(sent[1], "removeSubIssue(input")
        }

    /** 先頭へは次の Issue の前に、ほかの位置へは前の Issue の次に動かす */
    @Test
    fun movesSubIssue() =
        runTest {
            val editor = editor()
            editor.perform(shown.value!!, IssueAction.SetSubIssue(other, isOn = true))

            editor.perform(shown.value!!, IssueAction.MoveSubIssue(other, to = 0))
            assertEquals(listOf("other", "child"), shown.value?.subIssues?.map { it.id })
            editor.perform(shown.value!!, IssueAction.MoveSubIssue(other, to = 1))
            assertEquals(listOf("child", "other"), shown.value?.subIssues?.map { it.id })

            waitForSent(3)
            assertContains(sent[1], """"input":{"issueId":"issue","subIssueId":"other","beforeId":"child"}""")
            assertContains(sent[2], """"input":{"issueId":"issue","subIssueId":"other","afterId":"child"}""")
        }

    /** 「Blocked by」と「Blocking」は、同じ関係を逆の側から見たものである */
    @Test
    fun setsBlockers() =
        runTest {
            val editor = editor()

            editor.perform(shown.value!!, IssueAction.SetBlockedBy(other, isOn = true))
            editor.perform(shown.value!!, IssueAction.SetBlocking(other, isOn = true))
            assertEquals(listOf("blocker", "other"), shown.value?.blockedBy?.map { it.id })
            assertEquals(listOf(other), shown.value?.blocking)
            editor.perform(shown.value!!, IssueAction.SetBlocking(other, isOn = false))

            waitForSent(3)
            assertContains(sent[0], """"input":{"issueId":"issue","blockingIssueId":"other"}""")
            assertContains(sent[1], """"input":{"issueId":"other","blockingIssueId":"issue"}""")
            assertContains(sent[2], "removeBlockedBy(input")
        }

    @Test
    fun setsPull() =
        runTest {
            val editor = editor()

            editor.perform(shown.value!!, IssueAction.SetPull(pull, isOn = false))
            assertEquals(listOf("typed"), shown.value?.pulls?.map { it.id })

            waitForSent(1)
            assertContains(sent.single(), "removeCloseIssueReferences(input")
            assertContains(sent.single(), """"input":{"issueId":"issue","pullRequestIds":["pull"]}""")
        }

    private suspend fun waitForSent(count: Int) {
        val _ = progress.first { sent.size == count && it == Progress() }
    }

    private suspend fun TestScope.editor(): RelationEditor {
        val gitHub =
            fakeGitHub { request ->
                when {
                    "mutation" in request -> {
                        sent += request
                        """{"data": {}}"""
                    }

                    "planningStatuses" in request -> {
                        statusResponse()
                    }

                    else -> {
                        issueResponse()
                    }
                }
            }
        val issue = IssueApi(gitHub).load(IssueRef("toga4", "octavo", 12)).copy(parent = null)
        val tasks = TaskRunner(this) { progress.value = it }
        val changes = InstantChanges(tasks, load = { issue }) { shown.value = it }
        changes.reload()
        return RelationEditor(RelationApi(gitHub), changes, onSent = {})
    }
}
