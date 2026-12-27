package dev.clomie.octavo.feature.discussions

import dev.clomie.octavo.found
import dev.clomie.octavo.nodes

/** Discussion の検索の応答。1 件だけある */
fun discussionsResponse(title: String = "行番号の幅"): String =
    """{"data": {"search": ${found(
        """{
          "id": "a", "number": 7, "title": "$title", "closed": false, "isAnswered": true, "upvoteCount": 4,
          "updatedAt": "2026-01-02T03:04:05Z",
          "repository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"}},
          "author": {"__typename": "User", "login": "hana-k"},
          "category": {"id": "qa", "name": "Q&A", "emojiHTML": "<div>🙏</div>", "isAnswerable": true},
          "comments": {"totalCount": 2},
          "labels": ${nodes("""{"id": "l1", "name": "見た目", "color": "a2eeef"}""")}
        }""",
    )}}}"""

/** カテゴリの一覧の応答 */
fun categoriesResponse(): String =
    """{"data": {"repository": {"discussionCategories": ${nodes(
        """{"id": "qa", "name": "Q&A", "emojiHTML": "<div>🙏</div>", "isAnswerable": true}""",
        """{"id": "ideas", "name": "Ideas", "emojiHTML": "<div>💡</div>", "isAnswerable": false}""",
    )}}}}"""

/** Discussion を作る画面の問い合わせへの応答 */
fun newDiscussionResponse(body: String): String =
    when {
        "createDiscussion" in body -> """{"data": {"result": {"discussion": {"number": 12}}}}"""
        "discussionCategories(" in body -> categoriesResponse()
        else -> """{"data": {"repository": {"id": "id-of-octavo"}}}"""
    }
