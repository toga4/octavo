package dev.clomie.octavo.core.repository

/** [RepositorySummaryNode] の応答。[details] に、変えたい項目を足す */
fun repositorySummaryNode(
    name: String,
    stars: Int = 2_580,
    language: String = "Kotlin",
    description: String = "長い行を折り返す",
    pushedAt: String = "2026-12-20T09:00:00Z",
    isFork: Boolean = false,
) = """{"__typename": "Repository", "nameWithOwner": "$name", "description": "$description",
    "isPrivate": false, "isFork": $isFork, "isArchived": false, "parent": null,
    "primaryLanguage": {"name": "$language", "color": "#A97BFF"}, "stargazerCount": $stars, "forkCount": 3,
    "pushedAt": "$pushedAt", "createdAt": "2026-01-01T09:00:00Z"}"""
