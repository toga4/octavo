package dev.clomie.octavo.feature.recheck

import dev.clomie.octavo.nodes

/** コミットの一覧の応答。[commits] は、古い順に並べる */
internal fun commitsResponse(
    vararg commits: String,
    next: String? = null,
    head: String = "head",
    isMine: Boolean = true,
): String =
    """{"data": {"repository": {"pullRequest": {"headRefOid": "$head", "viewerDidAuthor": $isMine,
        "commits": ${nodes(*commits, next = next)}}}}}"""

/** 行の範囲と、それを変えたコミットの組。後の組ほど新しいコミットにする */
internal fun blameResponse(vararg ranges: Pair<IntRange, String>): String {
    val nodes =
        ranges.withIndex().joinToString { (index, range) ->
            """{"startingLine": ${range.first.first}, "endingLine": ${range.first.last},
                "commit": {"oid": "${range.second}", "committedDate": "2026-01-0${index + 1}T00:00:00Z"}}"""
        }
    return """{"data": {"repository": {"object": {"blame": {"ranges": [$nodes]}}}}}"""
}

internal fun commitNode(
    sha: String,
    author: String = """{"name": "花", "user": {"__typename": "User", "login": "hana-k"}}""",
): String =
    """{"commit": {"id": "id-$sha", "oid": "$sha", "messageHeadline": "$sha の題名", "committedDate": "2026-01-01T00:00:00Z",
        "additions": 24, "deletions": 9, "author": $author}}"""
