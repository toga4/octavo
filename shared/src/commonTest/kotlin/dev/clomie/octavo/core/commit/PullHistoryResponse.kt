package dev.clomie.octavo.core.commit

import dev.clomie.octavo.nodes

/** コミットの一覧の応答。[commits] は、古い順に並べる */
fun commitsResponse(
    vararg commits: String,
    next: String? = null,
    head: String = "head",
): String =
    """{"data": {"repository": {"pullRequest": {"headRefOid": "$head",
        "commits": ${nodes(*commits, next = next)}}}}}"""

fun commitNode(
    sha: String,
    author: String = """{"name": "花", "user": {"__typename": "User", "login": "hana-k"}}""",
): String =
    """{"commit": {"id": "id-$sha", "oid": "$sha", "messageHeadline": "$sha の題名", "committedDate": "2026-01-01T00:00:00Z",
        "additions": 24, "deletions": 9, "author": $author}}"""
