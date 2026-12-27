package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.IssueStatus.Stage
import dev.clomie.octavo.core.item.ItemControls
import dev.clomie.octavo.core.item.LockReason
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedPull
import dev.clomie.octavo.core.relation.relatedNode
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class IssueApiTest {
    private val sent = mutableListOf<String>()
    private var issue = issueResponse()
    private var status = statusResponse()

    @Test
    fun readsRelatedItems() =
        runTest {
            val issue = api().load(ref)

            assertEquals("一覧を足す", issue.title)
            assertEquals(listOf("ren-m"), issue.attributes.assignees.map { it.actor.name })
            assertEquals(listOf("enhancement"), issue.attributes.labels.map { it.name })
            assertEquals("v1.0", issue.attributes.milestone?.title)
            assertEquals("Feature", issue.attributes.type?.name)
            assertEquals(
                RelatedIssue(
                    "parent",
                    IssueRef("toga4", "octavo", 7),
                    "移行する",
                    IssueStatus("Todo", "Todo", Stage.Planned),
                ),
                issue.parent,
            )
            assertEquals(
                listOf(
                    RelatedIssue(
                        "child",
                        IssueRef("toga4", "octavo", 13),
                        "1 件を開く",
                        IssueStatus("Done", "Done", Stage.Completed),
                    ),
                ),
                issue.subIssues,
            )
            assertEquals(
                listOf(
                    RelatedPull("pull", PullRequestRef("toga4", "octavo", 42), "一覧の行を直す", PullState.Draft),
                    RelatedPull(
                        "typed",
                        PullRequestRef("toga4", "octavo", 43),
                        "本文に書いてつないだ PR",
                        PullState.Open,
                        isLinkedByText = true,
                    ),
                ),
                issue.pulls,
            )
            assertEquals(
                listOf(
                    RelatedIssue(
                        "blocker",
                        IssueRef("toga4", "octavo", 8),
                        "先に閉じる",
                        IssueStatus("In progress", "In progress", Stage.Started),
                    ),
                ),
                issue.blockedBy,
            )
            assertEquals(emptyList(), issue.blocking)
        }

    @Test
    fun readsControls() =
        runTest {
            assertEquals(
                ItemControls(
                    canSubscribe = true,
                    isLocked = true,
                    lockReason = LockReason.TooHeated,
                    canLock = true,
                    isPinned = true,
                    canPin = true,
                ),
                api().load(ref).controls,
            )
            assertEquals(listOf(true, true), api().load(ref).let { listOf(it.canTransfer, it.canDelete) })
        }

    @Test
    fun readsOriginalOfDuplicate() =
        runTest {
            assertEquals(null, api().load(ref).duplicateOf)
            issue = issueResponse(duplicateOf = relatedNode("original", number = 5, title = "Original issue"))

            assertEquals(
                RelatedIssue(
                    "original",
                    IssueRef("toga4", "octavo", 5),
                    "Original issue",
                    IssueStatus("In review", "In review", Stage.Finishing),
                ),
                api().load(ref).duplicateOf,
            )
        }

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
                    "Duplicate" to Stage.Duplicate,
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
            assertEquals(closed, api().load(ref).statusChoices.map { it.name })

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
            assertEquals(closed, api().load(ref).statusChoices.map { it.name })

            issue = issueResponse(canUpdate = false)
            assertEquals(emptyList(), api().load(ref).statusChoices)
        }

    @Test
    fun changesStatus() =
        runTest {
            val api = api()
            val issue = api.load(ref)

            api.setStatus(issue, issue.statusChoices.first { it.name == "In review" })
            IssueStatus.Basic.filterNot { it.isDuplicate }.forEach { api.setStatus(issue, it) }

            assertEquals(4, sent.size)
            assertContains(sent[0], "setIssueStatus(input")
            assertContains(sent[0], """"input":{"issueId":"issue","statusId":"In review"}""")
            assertContains(sent[1], "reopenIssue(input")
            assertContains(sent[1], """"input":{"issueId":"issue"}""")
            assertContains(sent[2], "closeIssue(input")
            assertContains(sent[2], """"input":{"issueId":"issue","stateReason":"COMPLETED"}""")
            assertContains(sent[3], """"input":{"issueId":"issue","stateReason":"NOT_PLANNED"}""")
        }

    /** 細かい状態を選べるかどうかで、送る mutation が変わる */
    @Test
    fun closesAsDuplicateOfOriginal() =
        runTest {
            val api = api()
            val issue = api.load(ref)
            val original = checkNotNull(issue.parent)

            api.setStatus(issue, issue.statusChoices.single { it.isDuplicate }, original)
            api.setStatus(issue, IssueStatus.Basic.single { it.isDuplicate }, original)

            assertContains(
                sent[0],
                """"input":{"issueId":"issue","statusId":"Duplicate","duplicateIssueId":"parent"}""",
            )
            assertContains(
                sent[1],
                """"input":{"issueId":"issue","stateReason":"DUPLICATE","duplicateIssueId":"parent"}""",
            )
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

                    else -> {
                        issue
                    }
                }
            },
        )

    private companion object {
        val ref = IssueRef("toga4", "octavo", 12)

        /** 開いているか閉じているかだけで見せるときに、閉じる状態 */
        val closed = listOf("Completed", "Not planned", "Duplicate")
    }
}
