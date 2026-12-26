package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.checks.job
import dev.clomie.octavo.nodes

/** コミットと、変えたファイルを読む REST API の応答 */
fun commitFilesResponse(
    sha: String,
    message: String,
    vararg files: String,
) = """{"sha": "$sha", "node_id": "commit-1", "commit": {"message": "$message"},
    "parents": [{"sha": "parent"}], "files": [${files.joinToString()}]}"""

/** コミットの見出しに見せることを読む問い合わせへの応答 */
fun commitResponse(
    headline: String = "行の色を切り出す",
    message: String = "",
    author: String = HANA,
    checks: String = """{"contexts": ${nodes(job("lint", "FAILURE"), job("test", "SUCCESS"))}}""",
    pulls: String = nodes(COMMIT_PULL),
) = """{"data": {"repository": {"object": {
    "id": "commit-1", "messageHeadline": "$headline", "messageBodyHTML": "$message",
    "committedDate": "2026-01-10T00:00:00Z", "author": $author, "statusCheckRollup": $checks,
    "parents": ${nodes("""{"oid": "0123456789", "messageHeadline": "前の変更"}""")},
    "associatedPullRequests": $pulls
}}}}"""

private const val HANA =
    """{"name": "Hana", "avatarUrl": null, "user": {"__typename": "User", "login": "hana-k", "avatarUrl": null}}"""

private const val COMMIT_PULL =
    """{"number": 42, "title": "長い行の見せ方を選べるようにする", "state": "MERGED", "isDraft": false,
        "repository": {"name": "octavo", "owner": {"login": "toga4"}}}"""
