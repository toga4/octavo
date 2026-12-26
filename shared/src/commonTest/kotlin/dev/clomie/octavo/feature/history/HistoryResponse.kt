package dev.clomie.octavo.feature.history

import dev.clomie.octavo.nodes

/** コミットの履歴の応答。[next] は、続きがあるときの位置 */
fun historyResponse(
    vararg commits: String,
    next: String? = null,
) = """{"data": {"repository": {"defaultBranchRef": {"name": "main"},
    "object": {"history": ${nodes(*commits, next = next)}}}}}"""

/** 指した版が無いときの応答 */
const val MISSING_REVISION =
    """{"data": {"repository": {"defaultBranchRef": {"name": "main"}, "object": null}}}"""

fun historyNode(
    sha: String,
    title: String = "$sha の変更",
    time: String = "2026-12-24T05:30:00Z",
    checks: String? = null,
) = """{"oid": "$sha", "messageHeadline": "$title", "committedDate": "$time", "additions": 24, "deletions": 9,
    "author": {"name": "Hana", "avatarUrl": null, "user": {"__typename": "User", "login": "hana-k", "avatarUrl": null}},
    "statusCheckRollup": ${checks?.let { """{"contexts": $it}""" }}}"""
