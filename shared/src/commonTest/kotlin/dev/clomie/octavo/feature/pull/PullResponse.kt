package dev.clomie.octavo.feature.pull

import dev.clomie.octavo.nodes

/** 概要の問い合わせへの応答 */
internal fun pullResponse(
    state: String = "OPEN",
    isDraft: Boolean = false,
    reviewDecision: String? = null,
    checks: String = nodes(),
    labels: String? = null,
    error: String? = null,
    bodyHtml: String = "本文の文章",
): String {
    val errors = error?.let { """, "errors": [{"message": "$it"}]""" }.orEmpty()
    return """
        {"data": {"repository": {"pullRequest": {
          "id": "pull-1", "title": "差分を読みやすくする", "bodyHTML": "${bodyHtml.replace("\"", "\\\"")}", "state": "$state", "isDraft": $isDraft,
          "createdAt": "2026-01-02T03:04:05Z", "additions": 1, "deletions": 2, "changedFiles": 3,
          "headRefName": "line-display", "headRefOid": "head", "baseRefName": "main",
          "viewerCanUpdate": true, "viewerCanReact": true, "viewerDidAuthor": true,
          "reviewDecision": ${reviewDecision?.let { "\"$it\"" }},
          "latestOpinionatedReviews": null, "labels": $labels, "reviewThreads": ${nodes()}, "commits": {"totalCount": 3},
          "lastCommit": {"nodes": [{"commit": {"statusCheckRollup": {"contexts": $checks}}}]}
        }}}$errors}
    """
}
