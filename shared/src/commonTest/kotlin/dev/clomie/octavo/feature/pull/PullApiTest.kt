package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.checks.suite
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.item.ItemControls
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.core.relation.relatedNode
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PullApiTest {
    private val ref = PullRequestRef("toga4", "octavo", 42)

    /** 本文の `Closes #番号` でつながった Issue は、手でつないだものと分ける */
    @Test
    fun readsClosingIssues() =
        runTest {
            val pull =
                load {
                    if ("nodes(ids" in it) {
                        """{"data": {"nodes": []}}"""
                    } else {
                        pullResponse(
                            closingIssues = nodes(relatedNode("a", 5, "選んだ Issue"), relatedNode("b", 6, "書いた Issue")),
                            manuallyLinkedIssues = nodes("""{"id": "a"}"""),
                        )
                    }
                }

            assertEquals(listOf(5 to false, 6 to true), pull.closingIssues.map { it.ref.number to it.isLinkedByText })
        }

    @Test
    fun readsEveryPageOfChecks() =
        runTest {
            val pull =
                load {
                    if ("cursor-1" in it) {
                        val checks = nodes(checkRun("lint", "FAILURE", isRequired = true))
                        """{"data": {"node": {"commits": {"nodes": [{"commit": {"statusCheckRollup": {"contexts": $checks}}}]}}}}"""
                    } else {
                        pullResponse(checks = nodes(checkRun("test", "SUCCESS"), next = "cursor-1"))
                    }
                }

            assertEquals(CheckSummary(listOf("lint"), running = 0, passed = 1, isBlocking = true), pull.checks)
        }

    /** 承認を待っている実行は、チェックが無くても数える */
    @Test
    fun countsHeldRuns() =
        runTest {
            val held = suite("CI", 100, "ACTION_REQUIRED")
            val pull = load { pullResponse(suites = nodes(held, suite("Docs", 200, "SUCCESS"))) }

            assertEquals(CheckSummary(emptyList(), running = 0, passed = 0, held = 1), pull.checks)
        }

    /** チェックを読み終えるのを待ってからほかの項目を読むと、概要が出るのが遅れる */
    @Test
    fun readsChecksAlongsidePull() =
        runTest {
            val asksChecks = CompletableDeferred<Unit>()
            val asksPull = CompletableDeferred<Unit>()

            val pull =
                load {
                    if ("lastCommit" in it) {
                        asksChecks.complete(Unit)
                        asksPull.await()
                    } else {
                        asksPull.complete(Unit)
                        asksChecks.await()
                    }
                    pullResponse(checks = nodes(checkRun("test", "SUCCESS")))
                }

            assertEquals(1, pull.checks.passed)
        }

    @Test
    fun readsState() =
        runTest {
            suspend fun stateOf(
                state: String,
                isDraft: Boolean,
            ) = load { pullResponse(state = state, isDraft = isDraft) }.state

            assertEquals(PullState.Draft, stateOf("OPEN", isDraft = true))
            assertEquals(PullState.Open, stateOf("OPEN", isDraft = false))
            assertEquals(PullState.Closed, stateOf("CLOSED", isDraft = true))
            assertEquals(PullState.Merged, stateOf("MERGED", isDraft = false))
        }

    @Test
    fun readsLabelColors() =
        runTest {
            val pull =
                load {
                    val labels =
                        nodes(
                            """{"id": "1", "name": "bug", "color": "d73a4a"}""",
                            """{"id": "2", "name": "odd", "color": "red"}""",
                        )
                    pullResponse(labels = labels)
                }

            assertEquals(
                listOf(Label("1", "bug", LabelColor.parse("d73a4a")), Label("2", "odd", null)),
                pull.attributes.labels,
            )
        }

    /** 書き込みか triage の権限があり、マージも閉じてもいない PR でだけ、レビュアーを変えられる */
    @Test
    fun readsWhoCanSetReviewers() =
        runTest {
            suspend fun canSet(
                permission: String?,
                state: String = "OPEN",
            ) = load { pullResponse(state = state, merge = MergeAnswer(permission = permission)) }.canSetReviewers

            assertEquals(listOf(true, true, false), listOf("WRITE", "TRIAGE", "READ").map { canSet(it) })
            assertEquals(false, canSet("ADMIN", state = "MERGED"))
        }

    /** PR は、書き込み権限があっても固定できない */
    @Test
    fun readsControls() =
        runTest {
            suspend fun controls(permission: String) =
                load { pullResponse(merge = MergeAnswer(permission = permission)) }.controls

            val shown = ItemControls(isSubscribed = true, canSubscribe = true)
            assertEquals(shown.copy(canLock = true), controls("WRITE"))
            assertEquals(shown, controls("TRIAGE"))
        }

    /** 取り消せるのは、書き込み権限があり、マージした PR だけである */
    @Test
    fun readsWhetherRevertible() =
        runTest {
            suspend fun canRevert(
                state: String,
                permission: String = "WRITE",
            ) = load { pullResponse(state = state, merge = MergeAnswer(permission = permission)) }.canRevert

            assertEquals(listOf(true, false, false), listOf("MERGED", "OPEN", "CLOSED").map { canRevert(it) })
            assertEquals(false, canRevert("MERGED", permission = "READ"))
        }

    @Test
    fun readsPullWithoutLabels() =
        runTest {
            assertEquals(emptyList(), load { pullResponse() }.attributes.labels)
        }

    @Test
    fun readsWhetherApprovalIsNeeded() =
        runTest {
            suspend fun satisfied(decision: String?) =
                load { pullResponse(reviewDecision = decision) }.isReviewSatisfied

            assertEquals(null, satisfied(null))
            assertEquals(true, satisfied("APPROVED"))
            assertEquals(false, satisfied("REVIEW_REQUIRED"))
        }

    @Test
    fun reportsWhyPullIsMissing() =
        runTest {
            val missing = "Could not resolve to a PullRequest with the number of 42."
            val restricted = "Although you appear to have the correct authorization credentials, access is restricted."

            for ((data, message) in listOf(
                """{"repository": {"pullRequest": null}}""" to missing,
                """{"repository": null}""" to restricted,
            )) {
                val error =
                    assertFailsWith<GitHubException.Refused> {
                        load { """{"data": $data, "errors": [{"message": "$message"}]}""" }
                    }
                assertEquals(message, error.message)
            }
        }

    @Test
    fun keepsReadablePartWithReason() =
        runTest {
            val pull = load { pullResponse(error = "Resource not accessible") }

            assertEquals("差分を読みやすくする", pull.title)
            assertEquals("Resource not accessible", pull.error)
        }

    /** ルールを読めなくても概要は使えるため、失敗として見せない */
    @Test
    fun ignoresUnreadableRules() =
        runTest {
            val pull = load { pullResponse(error = "Resource not accessible", errorField = "branchProtectionRule") }

            assertEquals(null, pull.error)
        }

    @Test
    fun changesState() =
        runTest {
            val bodies = mutableListOf<String>()
            val api =
                PullApi(
                    fakeGitHub {
                        bodies += it
                        if ("mutation" in it) """{"data":{"closePullRequest":{}}}""" else pullResponse()
                    },
                )

            api.changeState(PullChange.Close, api.load(ref))

            assertContains(bodies.last(), "closePullRequest(input: \$input)")
            assertContains(bodies.last(), """"input":{"pullRequestId":"pull-1"}""")
        }

    /** テストの GitHub が、どの変更もスキーマと照らす */
    @Test
    fun sendsEveryChange() =
        runTest {
            val sent = mutableListOf<String>()
            val api =
                PullApi(
                    fakeGitHub {
                        if ("mutation" in it) sent += it
                        if ("mutation" in it) """{"data": {}}""" else pullResponse()
                    },
                )
            val pull = api.load(ref)

            PullChange.entries.forEach { api.changeState(it, pull) }

            PullChange.entries.zip(sent).forEach { (change, request) -> assertContains(request, change.mutation) }
            assertEquals(PullChange.entries.size, sent.size)
        }

    private suspend fun load(answer: suspend (String) -> String): Pull = PullApi(fakeGitHub(answer)).load(ref)
}
