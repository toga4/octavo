package dev.clomie.octavo.feature.history

import dev.clomie.octavo.nodes

/** コミットの履歴の応答。[next] は、続きがあるときの位置 */
fun historyResponse(
    vararg commits: String,
    next: String? = null,
    isTag: Boolean = false,
) =
    """{"data": {"repository": {"defaultBranchRef": {"name": "main"}, "tag": ${if (isTag) """{"name": "v1"}""" else null},
    "object": {"history": ${nodes(*commits, next = next)}}}}}"""

/** 指した版が無いときの応答 */
const val MISSING_REVISION =
    """{"data": {"repository": {"defaultBranchRef": {"name": "main"}, "object": null}}}"""

fun historyNode(
    sha: String,
    title: String = "$sha の変更",
    time: String = "2026-12-24T05:30:00Z",
) =
    """{"id": "id-$sha", "oid": "$sha", "messageHeadline": "$title", "committedDate": "$time", "additions": 24, "deletions": 9,
    "author": {"name": "Hana", "avatarUrl": null, "user": {"__typename": "User", "login": "hana-k", "avatarUrl": null}}}"""

/** コミットの CI の結果の応答。[commits] は、番号とチェックの一覧である */
fun historyChecksResponse(vararg commits: Pair<String, String?>): String {
    val nodes =
        commits.joinToString { (sha, checks) ->
            """{"id": "id-$sha", "statusCheckRollup": ${checks?.let { """{"contexts": $it}""" }}}"""
        }
    return """{"data": {"nodes": [$nodes]}}"""
}
