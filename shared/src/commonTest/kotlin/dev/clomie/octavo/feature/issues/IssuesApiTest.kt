package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class IssuesApiTest {
    @Test
    fun searchesBothLists() =
        runTest {
            val api =
                api { body ->
                    val isAssigned = "is:open is:issue assignee:@me archived:false sort:updated-desc" in body
                    if (isAssigned) issuesResponse("a") else issuesResponse("b", number = 13, title = "作成した Issue")
                }

            val lists = api.lists()

            assertEquals(
                IssueItem(
                    id = "a",
                    ref = IssueRef("toga4", "octavo", 12),
                    owner = Actor("toga4", avatarUrl = null, isPerson = true),
                    title = "一覧を足す",
                    author = Actor("hana-k", avatarUrl = null, isPerson = true),
                    status = IssueStatus.of("OPEN", reason = null),
                    assignees = listOf(Actor("ren-m", avatarUrl = null, isPerson = true)),
                    subIssues = SubIssueCount(closed = 1, total = 3),
                    pulls = listOf(42),
                    comments = 2,
                    updatedAt = Instant.parse("2026-01-02T03:04:05Z"),
                    labels = listOf(Label("l1", "不具合", LabelColor.parse("d73a4a"))),
                ),
                lists.assigned.single(),
            )
            assertEquals(listOf("作成した Issue"), lists.created.map { it.title })
        }

    @Test
    fun readsStatuses() =
        runTest {
            val statuses = api { issueStatusesResponse() }.statuses(listOf("gone", "a", "none"))

            assertEquals(mapOf("a" to IssueStatus("4", "In review", IssueStatus.Stage.Finishing)), statuses)
        }

    /** public preview の API が変わっても、一覧は読める */
    @Test
    fun ignoresUnreadableStatuses() =
        runTest {
            val api = api { """{"errors": [{"message": "Field 'status' doesn't exist"}]}""" }

            assertEquals(emptyMap(), api.statuses(listOf("a")))
        }

    private suspend fun api(answer: (String) -> String) = IssuesApi(fakeGitHub { answer(it) })
}
