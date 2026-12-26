package dev.clomie.octavo.feature.issues

import dev.clomie.octavo.found
import dev.clomie.octavo.nodes

/** Issue の検索の応答。[id] の Issue が 1 件だけある */
internal fun issuesResponse(
    id: String = "a",
    number: Int = 12,
    title: String = "一覧を足す",
    state: String = "OPEN",
): String =
    """{"data": {"search": ${found(
        """{
          "id": "$id", "number": $number, "title": "$title", "state": "$state", "updatedAt": "2026-01-02T03:04:05Z",
          "repository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"}},
          "author": {"__typename": "User", "login": "hana-k"},
          "labels": ${nodes("""{"id": "l1", "name": "不具合", "color": "d73a4a"}""")},
          "assignees": ${nodes("""{"__typename": "User", "login": "ren-m"}""")},
          "subIssuesSummary": {"total": 3, "completed": 1},
          "closedByPullRequestsReferences": ${nodes("""{"number": 42}""")},
          "comments": {"totalCount": 2}
        }""",
    )}}}"""

/** 細かい状態の応答。[id] の Issue は In review である */
internal fun issueStatusesResponse(id: String = "a"): String {
    val started = """{"id": "3", "name": "In progress", "category": {"key": "started", "state": "OPEN"}}"""
    val finishing = """{"id": "4", "name": "In review", "category": {"key": "started", "state": "OPEN"}}"""
    val all = """"repository": {"planningStatuses": ${nodes(started, finishing)}}"""
    return """{"data": {"nodes": [
        null, {"id": "$id", "status": $finishing, $all}, {"id": "none", "status": null, $all}
    ]}}"""
}
