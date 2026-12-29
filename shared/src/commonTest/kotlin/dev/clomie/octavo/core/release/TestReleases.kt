package dev.clomie.octavo.core.release

import dev.clomie.octavo.nodes

/** GraphQL の Release の応答 */
fun releaseResponse(
    tag: String = "v0.1.202",
    name: String = "",
    isLatest: Boolean = true,
    body: String = "<ul><li>会話が違う行に付くのを直す</li></ul>",
    permission: String = "READ",
) =
    """{"data": {"repository": {"viewerPermission": "$permission", "isArchived": false, "release": {"id": "RE_1", "databaseId": 7, "tagName": "$tag", "name": "$name",
    "isDraft": false, "isPrerelease": false, "isLatest": $isLatest, "createdAt": "2026-12-24T00:00:00Z",
    "publishedAt": "2026-12-25T00:00:00Z", "author": {"__typename": "User", "login": "toga4", "avatarUrl": null},
    "tagCommit": {"oid": "7be20d1abcdef"}, "descriptionHTML": "$body", "viewerCanReact": true,
    "reactionGroups": [{"content": "HOORAY", "viewerHasReacted": false, "reactors": {"totalCount": 3}}]}}}}"""

/** REST API の、Release に付いたファイルの応答 */
const val ASSETS =
    """[{"id": 21, "name": "mapping.txt", "size": 57700000, "download_count": 2},
    {"id": 22, "name": "octavo.apk", "size": 11600000, "download_count": 5}]"""

/** 一覧に並べる Release の応答。[next] は、続きがあるときの位置 */
fun releasesResponse(
    vararg releases: String,
    next: String? = null,
    permission: String = "READ",
) = """{"data": {"repository": {"viewerPermission": "$permission", "isArchived": false, "releases": ${nodes(
    *releases,
    next = next,
)}}}}"""

fun releaseNode(
    tag: String,
    name: String = tag.removePrefix("v"),
    isLatest: Boolean = false,
    isPrerelease: Boolean = false,
    isDraft: Boolean = false,
    body: String = "",
) = """{"databaseId": 7, "tagName": "$tag", "name": "$name", "isDraft": $isDraft, "isPrerelease": $isPrerelease,
    "isLatest": $isLatest, "createdAt": "2026-12-24T00:00:00Z", "publishedAt": null,
    "url": "https://github.com/toga4/octavo/releases/tag/$tag", "shortDescriptionHTML": "$body"}"""
