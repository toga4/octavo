package dev.clomie.octavo.core.mention

import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class PeopleFinderTest {
    private val requests = mutableListOf<String>()
    private var found = emptyList<Person>()
    private var isOffline = false
    private var related = RELATED

    @Test
    fun putsStrongestRoleFirst() =
        runTest {
            finder().find("")
            advanceUntilIdle()

            assertEquals(
                listOf(
                    "hana-k" to Person.Role.PullAuthor,
                    "ren-m" to Person.Role.Reviewer,
                    "sora" to Person.Role.Reviewer,
                    "aoi-s" to Person.Role.Participant,
                    // かかわりの無い人の検索に出ても、重ねない
                    "ritsu" to null,
                ),
                found.map { it.login to it.role },
            )
            assertEquals(listOf("花", null), found.take(2).map { it.name })
        }

    @Test
    fun readsPeopleOfIssue() =
        runTest {
            related = RELATED_TO_ISSUE

            finder().find("")
            advanceUntilIdle()

            assertEquals(
                listOf(
                    "hana-k" to Person.Role.IssueAuthor,
                    "ren-m" to Person.Role.Assignee,
                    "aoi-s" to Person.Role.Participant,
                    "ritsu" to null,
                ),
                found.map { it.login to it.role },
            )
        }

    /** 1 文字ごとには探さず、同じ名前は 1 回だけ探す */
    @Test
    fun searchesAfterTypingPauses() =
        runTest {
            val finder = finder()
            finder.find("r")
            advanceTimeBy(100.milliseconds)
            finder.find("ri")
            advanceUntilIdle()
            finder.find("r")
            finder.find("ri")
            advanceUntilIdle()

            assertEquals(listOf("related", "ri"), requests)
        }

    @Test
    fun triesAgainAfterFailure() =
        runTest {
            val finder = finder()
            isOffline = true
            finder.find("")
            advanceUntilIdle()
            assertEquals(emptyList(), found)

            isOffline = false
            finder.find("r")
            advanceUntilIdle()
            assertEquals(5, found.size)
        }

    private suspend fun TestScope.finder(): PeopleFinder {
        val gitHub =
            fakeGitHub { body ->
                if (isOffline) throw IOException("接続できない")
                if ("mentionableUsers" in body) {
                    requests += Word.find(body)!!.groupValues[1]
                    MENTIONABLE
                } else {
                    requests += "related"
                    related
                }
            }
        return PeopleFinder(PullRequestRef("toga4", "octavo", 42), PeopleApi(gitHub), scope = this) { found = it }
    }

    private companion object {
        val Word = Regex(""""word":"([^"]*)"""")
        const val MENTIONABLE = """{"data": {"viewer": {"login": "me"}, "repository": {"mentionableUsers": {"nodes": [
            {"login": "ritsu", "name": "律"}, {"login": "ren-m", "name": ""}, {"login": "me"}]}}}}"""

        // bot とチームは、空の値で返る
        const val RELATED = """{"data": {"viewer": {"login": "me"}, "repository": {"issueOrPullRequest": {
            "__typename": "PullRequest",
            "author": {"login": "hana-k", "name": "花"},
            "participants": {"nodes": [{"login": "aoi-s"}, {"login": "hana-k"}, {"login": "ren-m"}, {"login": "me"}]},
            "reviewRequests": {"nodes": [{"requestedReviewer": {"login": "ren-m", "name": ""}}, {"requestedReviewer": {}}]},
            "latestOpinionatedReviews": {"nodes": [{"author": {"login": "sora"}}, {"author": null}]}}}}}"""

        const val RELATED_TO_ISSUE = """{"data": {"viewer": {"login": "me"}, "repository": {"issueOrPullRequest": {
            "__typename": "Issue",
            "author": {"login": "hana-k"},
            "participants": {"nodes": [{"login": "aoi-s"}, {"login": "ren-m"}, {"login": "me"}]},
            "assignees": {"nodes": [{"login": "ren-m"}, {"login": "hana-k"}]}}}}}"""
    }
}
