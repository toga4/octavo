package dev.clomie.octavo.core.artifact

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Issue か PR の artifact。[html] は、Issue の文書にだけある */
fun artifactNode(
    number: Int,
    type: String,
    name: String,
    body: String,
    html: String? = null,
    commit: String? = null,
): String =
    buildJsonObject {
        put("id", "artifact-$number")
        put("number", number)
        put("type", type)
        put("name", name)
        put("body", body)
        if (html != null) put("body_html", html)
        if (commit != null) put("commit_oid", commit)
        putJsonObject("creator") {
            put("login", "ren-m")
            put("id", 1)
        }
        putJsonObject("updated_by_actor") {
            put("login", "sample-agent[bot]")
            put("id", 2)
        }
        put("created_at", "2026-12-01T00:00:00Z")
        put("updated_at", "2026-12-02T00:00:00Z")
    }.toString()

/** 1 件を読んだときの応答 */
fun artifactDetail(node: String): String = """{"artifact": $node, "versions": [], "has_next_page": false}"""
