package dev.clomie.octavo.feature.project

import dev.clomie.octavo.nodes

internal fun projectItemsResponse(nodes: String) = """{"data": {"node": {"items": $nodes}}}"""

internal const val NONE = """{"nodes": [], "pageInfo": {"hasNextPage": false}}"""

private fun ids(vararg fields: Pair<String, String>) =
    nodes(*fields.map { (id, type) -> """{"id": "$id", "dataType": "$type"}""" }.toTypedArray())

private fun view(
    number: Int,
    layout: String,
    filter: String?,
    columns: String = NONE,
) = """{"number": $number, "name": "View $number", "layout": "$layout", "filter": ${filter?.let { "\"$it\"" }},
    "fields": ${ids("title" to "TITLE", "status" to "SINGLE_SELECT", "points" to "NUMBER")},
    "groupByFields": $NONE, "verticalGroupByFields": $columns,
    "sortByFields": ${nodes("""{"direction": "DESC", "field": {"id": "points", "dataType": "NUMBER"}}""")}}"""

internal val PROJECT_RESPONSE =
    """{"data": {"repositoryOwner": {"projectV2": {"id": "project", "number": 4, "title": "差分の見せ方", "closed": false, "viewerCanUpdate": true,
        "owner": {"__typename": "Organization", "login": "nagi"},
        "fields": ${nodes(
        """{"id": "title", "name": "Title", "dataType": "TITLE"}""",
        """{"id": "status", "name": "Status", "dataType": "SINGLE_SELECT", "options": [
            {"id": "todo", "name": "Todo", "color": "GREEN", "description": ""},
            {"id": "done", "name": "Done", "color": "PURPLE", "description": ""}]}""",
        """{"id": "points", "name": "Points", "dataType": "NUMBER"}""",
        """{"id": "due", "name": "Due", "dataType": "DATE"}""",
    )},
        "views": ${nodes(
        view(1, "TABLE_LAYOUT", "is:open "),
        view(2, "BOARD_LAYOUT", null, ids("status" to "SINGLE_SELECT")),
        view(3, "ROADMAP_LAYOUT", "is:open"),
    )}}}}}"""

private const val UPDATED = """"updatedAt": "2026-01-01T00:00:00Z""""
internal val PULL_ITEM =
    """{"id": "pull", $UPDATED, "content": {"__typename": "PullRequest", "id": "p", "number": 42, "title": "行番号",
        "pullState": "OPEN", "isDraft": false, "repository": {"name": "octavo", "owner": {"login": "toga4"}}},
        "fieldValues": ${nodes(
        """{"number": 2.5, "field": {"id": "points", "dataType": "NUMBER"}}""",
        """{"iterationId": "s1", "title": "Sprint 1", "startDate": "2026-01-05", "duration": 14,
            "field": {"id": "sprint", "dataType": "ITERATION"}}""",
        """{"issueFieldValue": {"text": "小"}, "field": {"id": "estimate", "dataType": "TEXT"}}""",
        "{}",
    )}}"""
internal val DRAFT_ITEM =
    """{"id": "draft", $UPDATED, "content": {"__typename": "DraftIssue", "id": "d", "title": "下書き"}, "fieldValues": $NONE}"""
internal const val HIDDEN_ITEM = """{"id": "hidden", $UPDATED, "content": null, "fieldValues": $NONE}"""
