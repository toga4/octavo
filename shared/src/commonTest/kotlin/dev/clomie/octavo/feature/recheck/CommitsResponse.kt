package dev.clomie.octavo.feature.recheck

import dev.clomie.octavo.nodes

/** コミットの一覧の応答。[commits] は、古い順に並べる */
internal fun commitsResponse(
    vararg commits: String,
    next: String? = null,
): String = """{"data": {"repository": {"pullRequest": {"commits": ${nodes(*commits, next = next)}}}}}"""

internal fun commitNode(
    sha: String,
    author: String = """{"name": "花", "user": {"__typename": "User", "login": "hana-k"}}""",
): String =
    """{"commit": {"oid": "$sha", "messageHeadline": "$sha の題名", "committedDate": "2026-01-01T00:00:00Z",
        "additions": 24, "deletions": 9, "author": $author}}"""
