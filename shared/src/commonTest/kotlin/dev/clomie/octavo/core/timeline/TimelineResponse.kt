package dev.clomie.octavo.core.timeline

import dev.clomie.octavo.nodes

internal fun timelineResponse(
    vararg nodes: String,
    next: String? = null,
    errors: String = "[]",
): String =
    """{"data": {"repository": {"item": {"timelineItems": ${nodes(*nodes, next = next)}}}}, "errors": $errors}"""

/** [type] の出来事。[fields] は、種類ごとの項目 */
internal fun happenedNode(
    type: String,
    id: String = type,
    fields: String = "",
): String =
    """{"__typename": "$type", "id": "$id", "createdAt": "2026-01-02T00:00:00Z",
        "actor": {"__typename": "User", "login": "hana-k", "avatarUrl": null}${if (fields.isEmpty()) "" else ", $fields"}}"""
