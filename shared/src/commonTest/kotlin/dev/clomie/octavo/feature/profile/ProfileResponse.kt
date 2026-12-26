package dev.clomie.octavo.feature.profile

import dev.clomie.octavo.core.repository.repositorySummaryNode
import dev.clomie.octavo.nodes

/** ページの問い合わせへの応答。[root] は、名前で探したか、自分のページかで変わる */
fun profileResponse(
    login: String = "hana-k",
    root: String = "repositoryOwner",
) = """{"data": {"$root": {
    "__typename": "User", "id": "U_1", "login": "$login", "avatarUrl": "https://avatars.example.com/$login",
    "name": "花田 花", "pronouns": "she/her", "location": "札幌", "websiteUrl": "hana.example.com/",
    "bioHTML": "<div>コードを読む人。<a class=\"user-mention\" href=\"https://github.com/nagi\">@nagi</a></div>",
    "companyHTML": "", "status": {"emojiHTML": "<div><g-emoji>🌴</g-emoji></div>", "message": "休暇中",
    "indicatesLimitedAvailability": true},
    "socialAccounts": ${nodes("""{"provider": "TWITTER", "displayName": "@hana", "url": "https://x.com/hana"}""")},
    "isViewer": false, "repositories": {"totalCount": 44}, "starredRepositories": {"totalCount": 168},
    "followers": {"totalCount": 1200}, "following": {"totalCount": 8},
    "organizations": ${nodes("""{"__typename": "Organization", "login": "nagi", "avatarUrl": "https://a/nagi"}""")},
    "itemShowcase": {"hasPinnedItems": true, "items": ${nodes(repositorySummaryNode("$login/wrap"), GIST)}}}}}"""

/** organization のページ。`errors` は、一部の項目を読めないときに GitHub が添える */
const val ORGANIZATION_RESPONSE = """{"data": {"repositoryOwner": {
    "__typename": "Organization", "id": "O_1", "login": "nagi",
    "avatarUrl": "https://avatars.example.com/nagi", "name": "Nagi",
    "descriptionHTML": "<div>静かな道具</div>", "location": null, "websiteUrl": null, "email": "hello@example.com",
    "twitterUsername": "nagi", "isVerified": true, "membersWithRole": null,
    "repositories": {"totalCount": 577},
    "itemShowcase": {"hasPinnedItems": false, "items": {"pageInfo": {"hasNextPage": false, "endCursor": null},
    "nodes": [null]}}}},
    "errors": [{"type": "FORBIDDEN", "path": ["repositoryOwner", "membersWithRole"], "message": "SAML"}]}"""

private const val GIST = """{"__typename": "Gist", "gistName": "0a1b2c", "gistDescription": "",
    "url": "https://gist.github.com/hana-k/0a1b2c", "updatedAt": "2026-12-01T09:00:00Z", "stargazerCount": 1,
    "files": [{"name": "wrap.kts", "language": {"name": "Kotlin", "color": "#A97BFF"}}]}"""
