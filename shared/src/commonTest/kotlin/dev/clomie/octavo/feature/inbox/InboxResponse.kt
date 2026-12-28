package dev.clomie.octavo.feature.inbox

/** 1 件の通知。[url] は、API での場所の、リポジトリより後ろの部分 */
fun threadNode(
    id: String,
    type: String = "PullRequest",
    url: String? = "pulls/$id",
    repository: String = "nagi/web",
    reason: String = "mention",
    isUnread: Boolean = true,
) = """{"id": "$id", "unread": $isUnread, "reason": "$reason", "updated_at": "2026-12-26T01:02:03Z",
    "subject": {"title": "$type $id", "type": "$type",
    "url": ${url?.let { "\"https://api.github.com/repos/$repository/$it\"" }}},
    "repository": {"full_name": "$repository",
    "owner": {"login": "${repository.substringBefore('/')}", "avatar_url": null, "type": "Organization"}}}"""
