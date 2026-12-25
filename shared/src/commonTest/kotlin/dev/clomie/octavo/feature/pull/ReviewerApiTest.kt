package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ReviewerApiTest {
    private val ref = PullRequestRef("toga4", "octavo", 42)
    private val hana = Actor("hana-k", avatarUrl = null, isPerson = true)
    private val bot = Actor("review-bot", avatarUrl = null, isPerson = false)
    private val team = Actor("nagi/design", avatarUrl = null, isPerson = false)

    /** GitHub のおすすめ・ほかの人・チームの順に並べ、作者と重なりを除く */
    @Test
    fun ordersCandidates() =
        runTest {
            val candidates = ReviewerApi(fakeGitHub { CANDIDATES }).candidates(ref, word = "")

            assertEquals(
                listOf(Candidate(hana, "花"), Candidate(bot), Candidate(REN), Candidate(team, "Design")),
                candidates,
            )
        }

    /** 権限が無くて人を読めないときに、候補が無いように見せない */
    @Test
    fun reportsReasonWithoutCandidates() =
        runTest {
            val api =
                ReviewerApi(
                    fakeGitHub {
                        """{"data": {"repository": {"collaborators": null, "owner": {}, "pullRequest": {}}},
                            "errors": [{"message": "Must have push access"}]}"""
                    },
                )

            val error = assertFailsWith<GitHubException.Refused> { api.candidates(ref, word = "") }

            assertEquals("Must have push access", error.message)
        }

    /** ほかの人への依頼を残して、1 人だけに頼む */
    @Test
    fun requestsReview() =
        runTest {
            val pull = pull()
            val sent = mutableListOf<String>()
            val api =
                ReviewerApi(
                    fakeGitHub {
                        sent += it
                        """{"data": {}}"""
                    },
                )

            listOf(hana, bot, team).forEach { api.request(pull, it) }

            assertContains(sent[0], """"input":{"pullRequestId":"pull-1","userLogins":["hana-k"],"union":true}""")
            assertContains(
                sent[1],
                """"input":{"pullRequestId":"pull-1","botLogins":["review-bot[bot]"],"union":true}""",
            )
            assertContains(sent[2], """"input":{"pullRequestId":"pull-1","teamSlugs":["nagi/design"],"union":true}""")
        }

    @Test
    fun cancelsRequest() =
        runTest {
            val pull = pull()
            val sent = mutableListOf<String>()
            val (gitHub, _) =
                fakeRestGitHub { request, body ->
                    sent += "${request.method.value} ${request.url.encodedPath} $body"
                    respond("{}")
                }

            listOf(hana, bot, team).forEach { ReviewerApi(gitHub).cancel(pull, it) }

            val path = "DELETE /repos/toga4/octavo/pulls/42/requested_reviewers"
            assertEquals(
                listOf(
                    """$path {"reviewers":["hana-k"],"team_reviewers":[]}""",
                    """$path {"reviewers":["review-bot[bot]"],"team_reviewers":[]}""",
                    """$path {"reviewers":[],"team_reviewers":["design"]}""",
                ),
                sent,
            )
        }

    private suspend fun pull() = PullApi(fakeGitHub { pullResponse() }).load(ref)

    private companion object {
        val REN = Actor("ren-m", avatarUrl = null, isPerson = true)
        const val AUTHOR = """{"__typename": "User", "id": "1", "login": "toga4"}"""
        const val HANA = """{"__typename": "User", "id": "2", "login": "hana-k", "name": "花"}"""
        val CANDIDATES =
            """
            {"data": {"repository": {
              "collaborators": ${nodes(
                AUTHOR,
                HANA,
                """{"__typename": "User", "id": "3", "login": "ren-m", "name": ""}""",
            )},
              "owner": {"teams": ${nodes(
                """{"__typename": "Team", "combinedSlug": "nagi/design", "name": "Design"}""",
            )}},
              "pullRequest": {
                "author": {"__typename": "User", "login": "toga4"},
                "suggestedReviewerActors": ${nodes(
                """{"reviewer": $HANA}""",
                """{"reviewer": {"__typename": "Bot", "id": "4", "login": "review-bot"}}""",
            )}
              }
            }}}
            """
    }
}
