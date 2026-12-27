package dev.clomie.octavo

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.listing.FoundSource
import dev.clomie.octavo.feature.history.FoundCommits
import dev.clomie.octavo.feature.history.HistoryApi
import dev.clomie.octavo.feature.issues.FoundIssues
import dev.clomie.octavo.feature.issues.IssuesApi
import dev.clomie.octavo.feature.people.CrowdApi
import dev.clomie.octavo.feature.people.FoundPeople
import dev.clomie.octavo.feature.pulls.FoundPulls
import dev.clomie.octavo.feature.pulls.PullsApi
import dev.clomie.octavo.feature.summaries.FoundRepositories
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** 検索の問い合わせを送る。GitHub が断る形なら、[fakeGitHub] がテストを失敗させる */
class FoundSourcesTest {
    private val sent = mutableListOf<String>()

    @Test
    fun asksForEveryKind() =
        runTest {
            val sources =
                listOf<Pair<String, (GitHubClient) -> FoundSource<*, *>>>(
                    "ISSUE_ADVANCED" to { FoundPulls(PullsApi(it)) },
                    "ISSUE_ADVANCED" to { FoundIssues(IssuesApi(it)) },
                    "REPOSITORY" to { FoundRepositories(it) },
                    "USER" to { FoundPeople(CrowdApi(it)) },
                )
            for ((type, source) in sources) {
                val page = source(gitHub(found(total = 7))).find("octavo", after = "next")

                assertEquals(7, page.total)
                assertContains(sent.last(), "type: $type")
                assertContains(sent.last(), """"after":"next"""")
            }
        }

    /** organization のアイコンは四角く描くため、人と見分ける */
    @Test
    fun tellsOrganizationsFromPeople() =
        runTest {
            val response =
                found(
                    """{"__typename": "User", "login": "hana-k", "name": "花", "viewerIsFollowing": true}""",
                    """{"__typename": "Organization", "login": "kinoha", "bio": "葉の図鑑", "viewerIsFollowing": false}""",
                )
            val people = FoundPeople(CrowdApi(gitHub(response))).find("a", after = null).nodes.firstPage()

            assertEquals(listOf(true, false), people.map { it.actor.isPerson })
            assertEquals(listOf(null, "葉の図鑑"), people.map { it.bio })
        }

    /** コミットは REST で探し、変えた行数を含む項目を、1 回の GraphQL で読み直す。読めないコミットは並べない */
    @Test
    fun readsFoundCommits() =
        runTest {
            val (gitHub, _) =
                fakeRestGitHub { request, body ->
                    if (request.url.encodedPath != "/graphql") {
                        assertEquals("a author:hana-k", request.url.parameters["q"])
                        val items = listOf("aaa", "bbb").map(::foundCommit)
                        return@fakeRestGitHub respond("""{"total_count": 2, "items": [${items.joinToString()}]}""")
                    }
                    assertContains(body, """"url1":"https://github.com/toga4/octavo/commit/bbb"""")
                    respond(
                        """{"data": {"commit0": {"id": "id-aaa", "oid": "aaa", "messageHeadline": "行番号をそろえる",
                          "committedDate": "2026-01-01T00:00:00Z", "additions": 24, "deletions": 9}, "commit1": null}}""",
                    )
                }

            val found = FoundCommits(gitHub, HistoryApi(gitHub)).find("a author:hana-k", after = null)

            val item = found.nodes.firstPage().single()
            assertEquals("toga4/octavo", "${item.repository}")
            assertEquals(listOf(24, 9), listOf(item.commit.additions, item.commit.deletions))
            assertEquals(2, found.total)
        }

    private fun foundCommit(sha: String) =
        """{"html_url": "https://github.com/toga4/octavo/commit/$sha",
          "repository": {"name": "octavo", "owner": {"login": "toga4"}}}"""

    private suspend fun gitHub(response: String) =
        fakeGitHub {
            sent += it
            """{"data": {"search": $response}}"""
        }
}
