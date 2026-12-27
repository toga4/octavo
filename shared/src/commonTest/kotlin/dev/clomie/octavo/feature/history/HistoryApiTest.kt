package dev.clomie.octavo.feature.history

import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HistoryApiTest {
    private val octavo = RepositoryRef("toga4", "octavo")
    private val bodies = mutableListOf<String>()

    /** `/commits/feature/x/src` の版は `feature/x` で、パスは `src` のことがある */
    @Test
    fun findsBranchWithSlash() =
        runTest {
            val api = api { if ("feature/x^{commit}" in it) historyResponse(historyNode("a1")) else MISSING_REVISION }

            val page = api.page(CodePlace(octavo, "feature", "x/src"), after = null)

            assertEquals(CodePlace(octavo, "feature/x", "src"), page.place)
            assertEquals(listOf("a1"), page.items.firstPage().map { it.commit.sha })
            assertEquals(2, bodies.size)
            assertContains(bodies.last(), """"path":"src"""")
        }

    @Test
    fun readsDefaultBranch() =
        runTest {
            val page = api { historyResponse() }.page(CodePlace(octavo), after = "c0ffee 49")

            assertEquals(CodePlace(octavo, "main"), page.place)
            assertContains(bodies.single(), "HEAD^{commit}")
            assertContains(bodies.single(), """"path":null""")
            assertContains(bodies.single(), """"after":"c0ffee 49"""")
        }

    /** URL から開いた版は、ブランチかタグかが分からない */
    @Test
    fun knowsTag() =
        runTest {
            val page = api { historyResponse(isTag = true) }.page(CodePlace(octavo, "v1"), after = null)

            assertEquals(true, page.isTag)
            assertContains(bodies.single(), """"tag":"refs/tags/v1"""")
        }

    @Test
    fun allowsEmptyRepository() =
        runTest {
            val api = api { """{"data": {"repository": {"defaultBranchRef": null, "object": null}}}""" }

            assertEquals(emptyList(), api.page(CodePlace(octavo), after = null).items.firstPage())
        }

    @Test
    fun failsForMissingRevision() =
        runTest {
            val failure =
                assertFailsWith<GitHubException.Refused> {
                    api { MISSING_REVISION }.page(CodePlace(octavo, "gone"), after = null)
                }

            assertEquals("gone not found", failure.message)
        }

    /** 1 ページに収まらないチェックは、数えていないものがあると分かるようにする */
    @Test
    fun countsChecks() =
        runTest {
            val passed = """{"__typename": "StatusContext", "context": "lint", "state": "SUCCESS"}"""
            val failed = """{"__typename": "StatusContext", "context": "test", "state": "FAILURE"}"""
            val response =
                historyChecksResponse("a1" to nodes(passed, failed), "b2" to nodes(passed, next = "100"), "c3" to null)

            val read = api { response }.checks(listOf("id-a1", "id-b2", "id-c3"))

            val checks = listOf("id-a1", "id-b2", "id-c3").map(read::getValue)
            assertEquals(listOf(listOf("test"), emptyList(), emptyList()), checks.map { it.failed })
            assertEquals(listOf(false, true, false), checks.map { it.isPartial })
            assertEquals(listOf(false, false, true), checks.map { it.isEmpty })
        }

    private suspend fun api(respond: (body: String) -> String) =
        HistoryApi(
            fakeGitHub { body ->
                bodies += body
                respond(body)
            },
        )
}
