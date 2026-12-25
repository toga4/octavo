package dev.clomie.octavo.feature.repositories

import dev.clomie.octavo.nodes

internal fun repositoryNode(
    owner: String,
    name: String,
    pushedAt: String? = "2026-01-02T00:00:00Z",
    branch: String? = "main",
) = """{"id": "$owner/$name", "name": "$name", "isPrivate": false,
    "owner": {"__typename": "User", "login": "$owner", "avatarUrl": null},
    "defaultBranchRef": ${branch?.let { """{"name": "$it"}""" }},
    "pushedAt": ${pushedAt?.let { "\"$it\"" }}, "createdAt": "2025-01-01T00:00:00Z"}"""

internal fun repositoriesResponse(
    vararg repositories: String,
    next: String? = null,
) = """{"data": {"viewer": {"repositories": ${nodes(*repositories, next = next)}}}}"""

internal fun statusNode(
    id: String,
    vararg checks: String,
    next: String? = null,
    version: String? = "v0.1.0",
) = """{"id": "$id",
    "defaultBranchRef": {"target": {"id": "commit-$id",
      "statusCheckRollup": {"contexts": ${nodes(*checks, next = next)}}}},
    "latestRelease": ${version?.let { """{"tagName": "$it"}""" }},
    "pullRequests": {"totalCount": 2}, "issues": {"totalCount": 12}}"""

internal fun statusesResponse(vararg statuses: String) = """{"data": {"nodes": [${statuses.joinToString()}]}}"""

internal fun check(
    name: String,
    conclusion: String,
) = """{"__typename": "CheckRun", "name": "$name", "status": "COMPLETED", "conclusion": "$conclusion",
    "startedAt": "2026-01-01T00:00:00Z", "checkSuite": {"app": {"name": "GitHub Actions"}, "workflowRun": null}}"""
