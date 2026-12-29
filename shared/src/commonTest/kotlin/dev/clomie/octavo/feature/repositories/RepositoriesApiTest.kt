package dev.clomie.octavo.feature.repositories

import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class RepositoriesApiTest {
    private val octavo = RepositoryRef("toga4", "octavo")

    @Test
    fun readsEveryPage() =
        runTest {
            val items =
                api {
                    if ("cursor-1" in it) {
                        repositoriesResponse(repositoryNode("nagi", "empty", pushedAt = null))
                    } else {
                        repositoriesResponse(repositoryNode("toga4", "octavo"), next = "cursor-1")
                    }
                }.list(pinned = listOf(octavo))

            assertEquals(listOf("toga4/octavo", "nagi/empty"), items.map { "${it.ref}" })
            // 空のリポジトリには push が無い
            assertEquals(Instant.parse("2025-01-01T00:00:00Z"), items.last().pushedAt)
        }

    /** ほかの人のリポジトリも、固定すれば並ぶ。消えたリポジトリは飛ばす */
    @Test
    fun addsPinnedRepositoriesOfOthers() =
        runTest {
            val tool = repositoryNode("hana-k", "tool", pushedAt = "2026-01-05T00:00:00Z")
            val items =
                api {
                    when {
                        "viewer" in it -> repositoriesResponse(repositoryNode("toga4", "octavo"))
                        "gone" in it -> """{"errors": [{"message": "Could not resolve to a Repository"}]}"""
                        else -> """{"data": {"repository": $tool}}"""
                    }
                }.list(pinned = listOf(octavo, RepositoryRef("hana-k", "tool"), RepositoryRef("hana-k", "gone")))

            assertEquals(listOf("hana-k/tool", "toga4/octavo"), items.map { "${it.ref}" })
        }

    @Test
    fun readsStatuses() =
        runTest {
            val statuses =
                buildMap {
                    api {
                        if ("commit-a" in it) {
                            """{"data": {"node": {"id": "commit-a", "statusCheckRollup":
                        {"contexts": ${nodes(check("lint", "FAILURE"))}}}}}"""
                        } else {
                            statusesResponse(
                                statusNode("a", check("build", "SUCCESS"), next = "cursor-1"),
                                "null",
                                // 空のリポジトリ
                                """{"id": "b", "defaultBranchRef": null, "latestRelease": null,
                            "pullRequests": {"totalCount": 0}, "issues": {"totalCount": 0}}""",
                            )
                        }
                    }.statuses(listOf("a", "x", "b"), known = emptySet(), onRead = ::putAll)
                }

            assertEquals(
                mapOf(
                    "a" to
                        RepositoryStatus("main", CheckSummary(listOf("lint"), 0, 1), "v0.1.0", pulls = 2, issues = 12),
                    "b" to RepositoryStatus(null, CheckSummary(emptyList(), 0, 0), null, pulls = 0, issues = 0),
                ),
                statuses,
            )
        }

    private suspend fun api(answer: (String) -> String) = RepositoriesApi(fakeGitHub(answer))
}
