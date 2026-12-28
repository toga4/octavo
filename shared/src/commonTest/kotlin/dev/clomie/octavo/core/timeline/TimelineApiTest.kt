package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Instant

class TimelineApiTest {
    private val pull = PullRequestRef("toga4", "octavo", 42)
    private val issue = IssueRef("toga4", "octavo", 12)

    @Test
    fun readsPull() =
        runTest {
            val user = """{"__typename": "User", "login": "ren-m", "avatarUrl": null}"""
            val list =
                api(
                    """{"__typename": "PullRequestCommit", "id": "commit", "commit": {"oid": "7be20d1aaaa",
                        "messageHeadline": "行を直す", "committedDate": "2026-01-01T00:00:00Z",
                        "author": {"name": "Ren", "avatarUrl": null, "user": null}}}""",
                    happenedNode("ReviewRequestedEvent", fields = """"person": $user"""),
                    happenedNode("PullRequestReview", "approved", """"reviewState": "APPROVED""""),
                    happenedNode("PullRequestReview", "commented", """"reviewState": "COMMENTED""""),
                    happenedNode(
                        "HeadRefForcePushedEvent",
                        fields = """"beforeCommit": {"oid": "9ab44e1aaaa"}, "afterCommit": null""",
                    ),
                    happenedNode(
                        "BaseRefForcePushedEvent",
                        fields = """"beforeCommit": {"oid": "9ab44e1aaaa"}, "afterCommit": {"oid": "7be20d1aaaa"}""",
                    ),
                    happenedNode(
                        "MergedEvent",
                        fields = """"value": "main", "relatedCommit": {"oid": "d00dfee", $REPOSITORY}""",
                    ),
                    // GitHub は、マージと同時に閉じた出来事も返す
                    happenedNode("ClosedEvent"),
                    happenedNode("HeadRefDeletedEvent", fields = """"value": "line-display""""),
                ).load(pull).activities

            assertEquals(
                listOf(
                    Change(ActivityKind.Commit, value = "行を直す", commit = RelatedCommit("7be20d1aaaa", null)),
                    Change(ActivityKind.ReviewRequested, people = list[1].changes.single().people),
                    Change(ActivityKind.Approved),
                    Change(ActivityKind.ForcePushed, before = "9ab44e1"),
                    Change(
                        ActivityKind.BaseForcePushed,
                        before = "9ab44e1",
                        value = "7be20d1",
                        push = RelatedPush("9ab44e1aaaa", "7be20d1aaaa", isBase = true),
                    ),
                    Change(
                        ActivityKind.Merged,
                        value = "main",
                        commit = RelatedCommit("d00dfee", RepositoryRef("toga4", "octavo")),
                    ),
                    Change(ActivityKind.BranchDeleted, value = "line-display"),
                ),
                list.map { it.changes.single() },
            )
            assertEquals(
                listOf("ren-m"),
                list[1]
                    .changes
                    .single()
                    .people
                    .map { it.name },
            )
            assertEquals("Ren" to Instant.parse("2026-01-01T00:00:00Z"), list[0].actor?.name to list[0].at)
        }

    /** GitHub が出来事を指すときの名前を、すべて持つ。マージと同時に閉じた出来事は見せないため、マージで代える */
    @Test
    fun readsNames() =
        runTest {
            val list =
                api(
                    happenedNode(
                        "PullRequestReview",
                        "approved",
                        """"reviewState": "APPROVED", "url": "https://github.com/toga4/octavo/pull/42#pullrequestreview-5"""",
                    ),
                    happenedNode("ReferencedEvent", "r", """"relatedCommit": {"oid": "d00dfee", $REPOSITORY}"""),
                    happenedNode("MergedEvent", "merged"),
                    happenedNode("ClosedEvent", "closed"),
                ).load(pull).activities

            assertEquals(
                listOf(setOf("approved", "pullrequestreview-5"), setOf("r", "d00dfee"), setOf("merged", "closed")),
                list.map { it.names },
            )
        }

    /** GitHub は、マージせずに閉じた PR にも、Issue と同じ「完了」の理由を付ける */
    @Test
    fun showsClosedPullAsClosed() =
        runTest {
            val list = api(happenedNode("ClosedEvent", fields = """"closedAs": "COMPLETED"""")).load(pull)

            assertEquals(listOf(ActivityKind.PullClosed), list.activities.map { it.changes.single().kind })
        }

    @Test
    fun readsRelatedItems() =
        runTest {
            val list =
                api(
                    happenedNode("SubIssueAddedEvent", fields = """"item": ${issueNode("child", 13)}"""),
                    happenedNode("CrossReferencedEvent", fields = """"willCloseTarget": true, "source": $PULL"""),
                    // つながりは、開いている Issue 自身も指す。リンクから開くと、持ち主の大文字・小文字が違うことがある
                    happenedNode("ConnectedEvent", fields = """"source": $PULL, "subject": ${issueNode("self", 12)}"""),
                    happenedNode("ClosedEvent", "by-pull", """"closedAs": "COMPLETED", "closer": $PULL"""),
                    happenedNode(
                        "ClosedEvent",
                        "by-commit",
                        """"closedAs": "NOT_PLANNED", "closer": {"oid": "d00dfee", $REPOSITORY}""",
                    ),
                ).page(issue.copy(owner = "Toga4"), ActivityOrder.OldestFirst, after = null)
                    .entries
                    .firstPage()
                    .map { (it as TimelineEntry.Happened).activity.changes.single() }

            val pull = RelatedItem.Pull(pull, "見せ方を選ぶ", PullState.Merged)
            val child =
                RelatedItem.Issue(
                    IssueRef("toga4", "octavo", 13),
                    "child",
                    IssueStatus("Todo", "Todo", IssueStatus.Stage.Planned),
                )
            val commit = RelatedCommit("d00dfee", RepositoryRef("toga4", "octavo"))
            assertEquals(
                listOf(
                    Change(ActivityKind.SubIssueAdded, items = listOf(child)),
                    Change(ActivityKind.ClosingReferenced, items = listOf(pull)),
                    Change(ActivityKind.Connected, items = listOf(pull)),
                    Change(ActivityKind.Completed, items = listOf(pull)),
                    Change(ActivityKind.NotPlanned, commit = commit),
                ),
                list,
            )
        }

    /** 権限の無いリポジトリを指す出来事が読めなくても、ほかの出来事を最後まで見せ、欠けていることを伝える */
    @Test
    fun showsReadableActivitiesOfEveryPage() =
        runTest {
            val forbidden = """[{"message": "Resource not accessible", "path": ["repository"]}]"""
            val api =
                TimelineApi(
                    fakeGitHub { body ->
                        if (""""after":"p2"""" in body) {
                            timelineResponse(happenedNode("UnlockedEvent"))
                        } else {
                            timelineResponse(happenedNode("LockedEvent"), "null", next = "p2", errors = forbidden)
                        }
                    },
                )

            val list = api.load(pull)

            assertEquals(listOf("LockedEvent", "UnlockedEvent"), list.activities.map { it.id })
            assertEquals("Resource not accessible", list.error)
        }

    /** コメントを、出来事の間の、GitHub が並べた所に入れる。畳んだコメントは見せない */
    @Test
    fun readsCommentsWithActivities() =
        runTest {
            val asked = mutableListOf<String>()
            val api =
                TimelineApi(
                    fakeGitHub { body ->
                        asked += body
                        issueTimelineResponse(
                            happenedNode("LockedEvent"),
                            commentNode("a"),
                            commentNode("spam", isMinimized = true),
                            happenedNode("UnlockedEvent"),
                            next = "p2",
                            commentCount = 40,
                        )
                    },
                )

            val oldest = api.page(issue, ActivityOrder.OldestFirst, after = null)
            val newest = api.page(issue, ActivityOrder.NewestFirst, after = "p1")

            assertEquals(listOf("LockedEvent", "a", "UnlockedEvent"), idsOf(oldest))
            assertEquals(listOf("UnlockedEvent", "a", "LockedEvent"), idsOf(newest))
            assertEquals(40 to "p2", newest.commentCount to newest.entries.next)
            assertContains(asked[0], "timelineItems(first: 30, after: \$after")
            assertContains(asked[1], "timelineItems(last: 30, before: \$after")
            assertContains(asked[1], """"after":"p1"""")
        }

    private fun idsOf(page: TimelinePage) =
        page.entries.firstPage().map {
            when (it) {
                is TimelineEntry.Happened -> it.activity.id
                is TimelineEntry.Said -> it.post.reactions.subjectId
            }
        }

    private suspend fun api(vararg nodes: String) =
        TimelineApi(fakeGitHub { body -> if ("planningStatuses" in body) STATUSES else timelineResponse(*nodes) })

    private fun issueNode(
        id: String,
        number: Int,
    ) = """{"id": "$id", "number": $number, "title": "$id", "issueState": "OPEN", "stateReason": null, $REPOSITORY}"""

    private companion object {
        const val REPOSITORY = """"repository": {"name": "octavo", "owner": {"login": "toga4"}}"""
        const val PULL =
            """{"id": "pull", "number": 42, "title": "見せ方を選ぶ", "pullState": "MERGED", "isDraft": false, $REPOSITORY}"""
        const val STATUSES = """{"data": {"nodes": [
            {"id": "child", "status": {"id": "Todo", "name": "Todo", "category": {"key": "planned", "state": "OPEN"}}, "repository": {}}
        ]}}"""
    }
}
