package dev.clomie.octavo.feature.overview

import dev.clomie.octavo.core.checks.job
import dev.clomie.octavo.nodes

/** 概要のうち、すぐに読めるもの。[commit] が null なら、空のリポジトリにする */
internal fun overviewResponse(
    commit: String? = "c0ffee",
    stars: Int = 12,
    isStarred: Boolean = false,
    release: String? = "v0.1.202",
): String {
    val latest = release?.let { """{"tagName": "$it", "publishedAt": "2026-12-26T03:00:00Z"}""" }
    val branch =
        commit?.let {
            """{"name": "main", "target": {"id": "C_$it", "oid": "$it", "messageHeadline": "概要のタブを足す",
              "committedDate": "2026-12-26T06:00:00Z", "author": {"name": "Hana", "avatarUrl": null,
              "user": {"__typename": "User", "login": "hana-k", "avatarUrl": null}}}}"""
        }
    return """{"data": {"repository": {"id": "R_1", "descriptionHTML": "<div>静かに使える道具</div>",
      "homepageUrl": "octavo.example.com/", "isPrivate": false, "isFork": true, "isArchived": false,
      "parent": {"nameWithOwner": "nagi/octavo"},
      "repositoryTopics": ${nodes("""{"topic": {"name": "kotlin"}}""", """{"topic": {"name": "android"}}""")},
      "stargazerCount": $stars, "forkCount": 3, "viewerHasStarred": $isStarred, "watchers": {"totalCount": 2},
      "languages": {"totalSize": 3000000000, "edges": [
        {"size": 2400000000, "node": {"name": "Kotlin", "color": "#A97BFF"}},
        {"size": 600000000, "node": {"name": "Shell", "color": null}}]},
      "latestRelease": $latest, "defaultBranchRef": $branch}}}"""
}

/** 後から読むもの。[next] は、チェックが 1 ページに収まらないときの、続きの位置 */
internal fun overviewDetailsResponse(
    commit: String = "c0ffee",
    next: String? = null,
): String =
    """{"data": {
      "repository": {"releases": {"totalCount": 97}, "refs": {"totalCount": 12}},
      "commit": {"id": "C_$commit", "history": {"totalCount": 560},
        "statusCheckRollup": {"contexts": ${nodes(job("lint"), next = next)}}}}}"""

internal const val CONTRIBUTORS_RESPONSE =
    """[{"login": "hana-k", "avatar_url": "https://a/h?v=4", "type": "User"},
      {"login": "dependabot[bot]", "avatar_url": "https://a/d?v=4", "type": "Bot"}]"""

internal const val LICENSE_RESPONSE =
    """{"path": "LICENSE", "license": {"name": "MIT License", "spdx_id": "MIT"}}"""

internal const val README_RESPONSE = """<div data-path="README.md"><p>自分用のアプリ</p></div>"""
