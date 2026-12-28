package dev.clomie.octavo.feature.discussion

import dev.clomie.octavo.nodes

/** GraphQL のコメント。[replies] が null なら、返事か答えとして返す */
fun discussionCommentNode(
    id: String,
    html: String = "<p>$id</p>",
    isAnswer: Boolean = false,
    isMine: Boolean = false,
    canMark: Boolean = !isAnswer,
    isDeleted: Boolean = false,
    isMinimized: Boolean = false,
    replies: String? = null,
): String =
    """{"id": "$id", "url": "https://github.com/toga4/octavo/discussions/7#discussioncomment-$id",
        "author": {"__typename": "User", "login": "ren-m"}, "createdAt": "2026-01-02T03:04:05Z",
        "bodyHTML": "$html", "deletedAt": ${if (isDeleted) "\"2026-01-03T00:00:00Z\"" else "null"},
        "isMinimized": $isMinimized, "isAnswer": $isAnswer, "viewerCanMarkAsAnswer": $canMark,
        "viewerCanUnmarkAsAnswer": $isAnswer, "viewerCanDelete": $isMine,
        "upvoteCount": 1, "viewerHasUpvoted": false, "viewerCanUpvote": true, "viewerCanUpdate": $isMine, "viewerDidAuthor": $isMine,
        "viewerCanReact": true ${replies?.let { ""","replies": $it""" }.orEmpty()}}"""

/** 1 つの Discussion の応答。[more] は、付け足す項目 */
fun discussionResponse(
    more: String = "",
    labels: String = nodes(),
): String =
    discussionData(
        """{"id": "discussion", "title": "行番号の幅", "bodyHTML": "<p>そろえたい</p>",
            "createdAt": "2026-01-01T00:00:00Z", ${if ("\"closed\"" in more) "" else "\"closed\": false,"} "viewerCanLabel": true, "viewerCanClose": true,
            "viewerCanReopen": false, "viewerCanDelete": true, "upvoteCount": 4, "viewerHasUpvoted": true,
            "viewerCanUpvote": true, "viewerCanUpdate": true, "viewerDidAuthor": true,
            "viewerCanReact": true, "author": {"__typename": "User", "login": "hana-k"},
            "category": {"id": "qa", "name": "Q&A", "emojiHTML": "<div>🙏</div>", "isAnswerable": true},
            "labels": $labels, "comments": {"totalCount": 3} $more}""",
    )

/** 1 ページのコメントの応答 */
fun discussionCommentsResponse(comments: String): String = discussionData("""{"comments": $comments}""")

private fun discussionData(discussion: String) = """{"data": {"repository": {"discussion": $discussion}}}"""
