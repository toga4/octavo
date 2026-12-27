package dev.clomie.octavo.core.attribute

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class AssigneeApiTest {
    private val ref = PullRequestRef("toga4", "octavo", 12)
    private val ren = Assignee("3", Actor("ren-m", avatarUrl = null, isPerson = true), "蓮")

    @Test
    fun readsCandidates() =
        runTest {
            val actors = nodes("""{"__typename": "User", "id": "3", "login": "ren-m", "name": "蓮"}""")
            val answer = """{"data": {"repository": {"issueOrPullRequest": {"suggestedActors": $actors}}}}"""

            assertEquals(listOf(ren), AssigneeApi(fakeGitHub { answer }).candidates(ref, word = "r"))
        }

    @Test
    fun addsAndRemoves() =
        runTest {
            val sent = mutableListOf<String>()
            val api =
                AssigneeApi(
                    fakeGitHub {
                        sent += it
                        """{"data": {}}"""
                    },
                )

            api.set("pull-1", ren, isOn = true)
            api.set("pull-1", ren, isOn = false)

            assertContains(sent[0], "addAssigneesToAssignable(input")
            assertContains(sent[0], """"input":{"assignableId":"pull-1","assigneeIds":["3"]}""")
            assertContains(sent[1], "removeAssigneesFromAssignable(input")
            assertContains(sent[1], """"input":{"assignableId":"pull-1","assigneeIds":["3"]}""")
        }
}
