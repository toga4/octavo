package dev.clomie.octavo

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.listing.FoundSource
import dev.clomie.octavo.feature.issues.FoundIssues
import dev.clomie.octavo.feature.issues.IssuesApi
import dev.clomie.octavo.feature.people.CrowdApi
import dev.clomie.octavo.feature.people.FoundPeople
import dev.clomie.octavo.feature.pulls.FoundPulls
import dev.clomie.octavo.feature.pulls.PullsApi
import dev.clomie.octavo.feature.summaries.FoundRepositories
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

    private suspend fun gitHub(response: String) =
        fakeGitHub {
            sent += it
            """{"data": {"search": $response}}"""
        }
}
