package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.IssueStatus.Stage
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class IssueApiTest {
    private val sent = mutableListOf<String>()
    private var issue = issueResponse()
    private var status = statusResponse()
    private var nextComments = nodes()

    @Test
    fun readsRelatedItems() =
        runTest {
            val issue = api().load(ref)

            assertEquals("一覧を足す", issue.title)
            assertEquals(listOf("ren-m"), issue.assignees.map { it.actor.name })
            assertEquals(listOf("enhancement"), issue.labels.map { it.name })
            assertEquals(
                RelatedIssue(IssueRef("toga4", "octavo", 7), "移行する", IssueStatus("Todo", "Todo", Stage.Planned)),
                issue.parent,
            )
            assertEquals(
                listOf(
                    RelatedIssue(
                        IssueRef("toga4", "octavo", 13),
                        "1 件を開く",
                        IssueStatus("Done", "Done", Stage.Completed),
                    ),
                ),
                issue.subIssues,
            )
            assertEquals(
                listOf(RelatedPull(PullRequestRef("toga4", "octavo", 42), "一覧の行を直す", PullState.Draft)),
                issue.pulls,
            )
        }

    /** 元の Issue を指定する必要がある Duplicate だけは、選ばせない */
    @Test
    fun readsStatuses() =
        runTest {
            val issue = api().load(ref)

            assertEquals(IssueStatus("In progress", "In progress", Stage.Started), issue.status)
            assertEquals(
                listOf(
                    "Draft" to Stage.Draft,
                    "Backlog" to Stage.Backlog,
                    "Todo" to Stage.Planned,
                    "In progress" to Stage.Started,
                    "In review" to Stage.Finishing,
                    "Done" to Stage.Completed,
                    "Not planned" to Stage.Dropped,
                ),
                issue.statusChoices.map { it.name to it.stage },
            )
        }

    /** public preview の API が変わっても、Issue は読める */
    @Test
    fun showsOnlyOpenOrClosedWithoutStatuses() =
        runTest {
            status = """{"errors": [{"message": "Field 'planningStatuses' doesn't exist"}]}"""

            assertEquals("Open", api().load(ref).status.name)
            assertEquals(listOf("Completed", "Not planned"), api().load(ref).statusChoices.map { it.name })

            issue = issueResponse(state = "CLOSED", stateReason = "NOT_PLANNED")
            assertEquals("Not planned", api().load(ref).status.name)
            assertEquals(listOf("Open"), api().load(ref).statusChoices.map { it.name })
        }

    /** ほかの人のリポジトリで自分が作った Issue は、細かい状態を選べないが、閉じられる */
    @Test
    fun closesWithoutPermissionToSetStatus() =
        runTest {
            status = statusResponse(canSetStatus = false)
            assertEquals("In progress", api().load(ref).status.name)
            assertEquals(listOf("Completed", "Not planned"), api().load(ref).statusChoices.map { it.name })

            issue = issueResponse(canUpdate = false)
            assertEquals(emptyList(), api().load(ref).statusChoices)
        }

    @Test
    fun readsEveryCommentExceptMinimized() =
        runTest {
            issue = issueResponse(comments = nodes(commentNode("a"), commentNode("b", isMinimized = true), next = "p2"))
            nextComments = nodes(commentNode("c"))

            assertEquals(listOf("a", "c"), api().load(ref).comments.map { it.reactions.subjectId })
        }

    @Test
    fun changesStatus() =
        runTest {
            val api = api()
            val issue = api.load(ref)

            api.setStatus(issue, issue.statusChoices.first { it.name == "In review" })
            IssueStatus.Basic.forEach { api.setStatus(issue, it) }

            assertEquals(4, sent.size)
            assertContains(sent[0], "setIssueStatus(input")
            assertContains(sent[0], """"input":{"issueId":"issue","statusId":"In review"}""")
            assertContains(sent[1], "reopenIssue(input")
            assertContains(sent[1], """"input":{"issueId":"issue"}""")
            assertContains(sent[2], "closeIssue(input")
            assertContains(sent[2], """"input":{"issueId":"issue","stateReason":"COMPLETED"}""")
            assertContains(sent[3], """"input":{"issueId":"issue","stateReason":"NOT_PLANNED"}""")
        }

    private suspend fun api() =
        IssueApi(
            fakeGitHub { body ->
                when {
                    "mutation" in body -> {
                        sent += body
                        """{"data": {}}"""
                    }

                    "planningStatuses" in body -> {
                        status
                    }

                    "node(id" in body -> {
                        """{"data": {"node": {"comments": $nextComments}}}"""
                    }

                    else -> {
                        issue
                    }
                }
            },
        )

    private companion object {
        val ref = IssueRef("toga4", "octavo", 12)
    }
}
