package dev.clomie.octavo.core.relation

import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.feature.issues.issueStatusesResponse
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RelatedIssueApiTest {
    private val ref = IssueRef("toga4", "octavo", 12)
    private val sent = mutableListOf<String>()

    /** 今見ている Issue 自身は、候補から除く */
    @Test
    fun listsRecentIssues() =
        runTest {
            val found = api(response(issues = nodes(node(13), node(12), node(7)))).candidates(ref, "")

            assertEquals(listOf(13, 7), found.map { it.ref.number })
            assertContains(sent.single(), """"hasWord":false""")
            assertContains(sent.single(), """"hasNumber":false""")
        }

    /** 番号が合うものを先頭に、残りを新しい順に並べる */
    @Test
    fun findsByTitleAndNumber() =
        runTest {
            val response =
                response(issue = node(4), issues = nodes(node(41), node(20)), search = nodes(node(30), node(4)))

            val found = api(response).candidates(ref, "#4")

            assertEquals(listOf(4, 41, 30, 20), found.map { it.ref.number })
            assertContains(sent.single(), """"search":"repo:toga4/octavo is:issue in:title (#4)","hasWord":true""")
            assertContains(sent.single(), """"number":4,"hasNumber":true""")
        }

    @Test
    fun ignoresMissingNumberOnly() =
        runTest {
            fun failed(field: String) =
                response(
                    issues = nodes(node(7)),
                    errors = """[{"message": "読めない", "path": ["repository", "$field"]}]""",
                )

            assertEquals(listOf(7), api(failed("issue")).candidates(ref, "99999").map { it.ref.number })
            assertFailsWith<GitHubException.Refused> { api(failed("issues")).candidates(ref, "99999") }
        }

    @Test
    fun showsDetailedStatusIfReadable() =
        runTest {
            val response = response(issues = nodes(node(7, id = "a"), node(6, id = "b")))

            assertEquals(
                listOf("In review", "Open"),
                api(response).candidates(ref, "").map { it.status.name },
            )
        }

    @Test
    fun matchesNumberOrEveryWordOfTitle() {
        val issue = RelatedIssue("a", IssueRef("toga4", "octavo", 128), "検索の結果を Diff に出す", IssueStatus.Basic.first())

        listOf("", "12", "#128", "結果", "diff 検索", "検索　結果").forEach { assertTrue(issue.matches(it), it) }
        listOf("28", "#13", "検索 一覧").forEach { assertFalse(issue.matches(it), it) }
    }

    private suspend fun api(response: String) =
        RelatedIssueApi(
            fakeGitHub { body ->
                if ("planningStatuses" in body) {
                    issueStatusesResponse()
                } else {
                    sent += body
                    response
                }
            },
        )

    private fun node(
        number: Int,
        id: String = "issue-$number",
    ) = relatedNode(id, number, "Issue $number")

    private fun response(
        issues: String,
        issue: String? = null,
        search: String? = null,
        errors: String = "[]",
    ) = """{"data": {"repository": {"issue": $issue, "issues": $issues}, "search": $search}, "errors": $errors}"""
}
