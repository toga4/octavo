package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class AssigneeApiTest {
    private val ref = IssueRef("toga4", "octavo", 12)
    private val ren = Assignee("3", Actor("ren-m", avatarUrl = null, isPerson = true), "蓮")

    @Test
    fun readsCandidates() =
        runTest {
            val actors = nodes("""{"__typename": "User", "id": "3", "login": "ren-m", "name": "蓮"}""")
            val api =
                AssigneeApi(fakeGitHub { """{"data": {"repository": {"issue": {"suggestedActors": $actors}}}}""" })

            assertEquals(listOf(ren), api.candidates(ref, word = "r"))
        }

    @Test
    fun addsAndRemoves() =
        runTest {
            val sent = mutableListOf<String>()
            val gitHub =
                fakeGitHub {
                    sent += it
                    if ("mutation" in it) """{"data": {}}""" else issueResponse()
                }
            val issue = IssueApi(gitHub).load(ref)
            sent.clear()

            AssigneeApi(gitHub).set(issue, ren, isOn = true)
            AssigneeApi(gitHub).set(issue, ren, isOn = false)

            assertContains(sent[0], "addAssigneesToAssignable(input")
            assertContains(sent[0], """"input":{"assignableId":"issue","assigneeIds":["3"]}""")
            assertContains(sent[1], "removeAssigneesFromAssignable(input")
            assertContains(sent[1], """"input":{"assignableId":"issue","assigneeIds":["3"]}""")
        }
}
