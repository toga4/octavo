package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class IssueMoveApiTest {
    private val sent = mutableListOf<String>()

    /** 書き込めないリポジトリ・別の持ち主のリポジトリ・今のリポジトリは、選べない */
    @Test
    fun findsWritableRepositoriesOfSameOwner() =
        runTest {
            val targets =
                targets(
                    repository("octavo"),
                    repository("sample-api"),
                    repository("read-only", permission = "READ"),
                    repository("elsewhere", owner = "hana-k"),
                )

            assertEquals(listOf(RepositoryRef("toga4", "sample-api")), targets.map { it.repository })
            assertEquals(listOf("sample-api-id"), targets.map { it.id })
        }

    /** 非公開のリポジトリからは、公開しているリポジトリへ移せない */
    @Test
    fun keepsPrivateIssueInPrivate() =
        runTest {
            val targets =
                targets(
                    repository("octavo", isPrivate = true),
                    repository("sample-api"),
                    repository("notes", isPrivate = true),
                )

            assertEquals(listOf("notes"), targets.map { it.repository.name })
        }

    @Test
    fun returnsNewPlace() =
        runTest {
            val owner = """{"__typename": "User", "login": "toga4"}"""
            val moved = """{"number": 3, "repository": {"name": "sample-api", "owner": $owner}}"""
            val target = TransferTarget("sample-api-id", RepositoryRef("toga4", "sample-api"))

            val place = api("""{"data": {"result": {"issue": $moved}}}""").transfer("issue", target)

            assertEquals(IssueRef("toga4", "sample-api", 3), place)
            assertContains(sent.single(), """"input":{"issueId":"issue","repositoryId":"sample-api-id"}""")
        }

    private suspend fun targets(vararg repositories: String): List<TransferTarget> =
        api("""{"data": {"viewer": {"repositories": ${nodes(*repositories)}}}}""")
            .targets(from = RepositoryRef("Toga4", "Octavo"))

    private suspend fun api(response: String) =
        IssueMoveApi(
            fakeGitHub {
                sent += it
                response
            },
        )

    private fun repository(
        name: String,
        owner: String = "toga4",
        permission: String = "WRITE",
        isPrivate: Boolean = false,
    ) = """{"id": "$name-id", "isPrivate": $isPrivate, "viewerPermission": "$permission", "name": "$name",
        "owner": {"__typename": "User", "login": "$owner"}}"""
}
