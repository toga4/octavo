package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.nodes

internal fun timelineResponse(
    vararg nodes: String,
    next: String? = null,
    errors: String = "[]",
): String =
    """{"data": {"repository": {"item": {"timelineItems": ${nodes(*nodes, next = next)}}}}, "errors": $errors}"""

/** Issue の、コメントと出来事の 1 ページ。GitHub は、起きた順に返す */
internal fun issueTimelineResponse(
    vararg nodes: String,
    next: String? = null,
    commentCount: Int = 0,
    errors: String = "[]",
): String =
    """{"data": {"repository": {"item": {"comments": {"totalCount": $commentCount},
        "timelineItems": ${nodes(*nodes, next = next)}}}}, "errors": $errors}"""

/** タイムラインに並ぶコメント */
internal fun commentNode(
    id: String,
    bodyHtml: String = id,
    canUpdate: Boolean = false,
    isMinimized: Boolean = false,
): String =
    """{"__typename": "IssueComment", "id": "$id", "createdAt": "2026-01-02T00:00:00Z",
        "bodyHTML": "${bodyHtml.replace("\"", "\\\"")}", "isMinimized": $isMinimized, "viewerCanUpdate": $canUpdate, "viewerCanDelete": $canUpdate,
        "viewerDidAuthor": true, "viewerCanReact": true}"""

/** [type] の出来事。[fields] は、種類ごとの項目 */
internal fun happenedNode(
    type: String,
    id: String = type,
    fields: String = "",
): String =
    """{"__typename": "$type", "id": "$id", "createdAt": "2026-01-02T00:00:00Z",
        "actor": {"__typename": "User", "login": "hana-k", "avatarUrl": null}${if (fields.isEmpty()) "" else ", $fields"}}"""
