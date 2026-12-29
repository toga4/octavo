package dev.clomie.octavo

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.commit.commitNode
import dev.clomie.octavo.core.commit.commitsResponse
import dev.clomie.octavo.core.timeline.timelineResponse
import dev.clomie.octavo.feature.pull.pullResponse
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test

/** ほかの人の PR をレビューする、アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class ReviewAppTest {
    /** 前回のレビューで見たコミット */
    private var reviewed = "old"

    protected val platform =
        FakePlatform(token = "token-1") { request ->
            val body = request.body.toByteArray().decodeToString()
            if ("addPullRequestReview" in body) reviewed = "head"
            respond(
                when {
                    request.url.encodedPath.endsWith("/files") -> FILES
                    request.url.encodedPath == "/search/code" -> """{"total_count": 0, "items": []}"""
                    "content0" in body -> FILE
                    "addPullRequestReview" in body -> """{"data": {}}"""
                    "reviews(first: 1, states: PENDING)" in body -> TARGET
                    "viewerLatestReview" in body -> commits()
                    "changeType" in body -> ENTRIES
                    "isGenerated" in body -> GENERATED
                    "timelineItems(" in body -> timelineResponse()
                    "list: " in body -> TALKS
                    else -> pullResponse()
                },
            )
        }

    /** 新しい変更だけを見てから、レビューを送る。差分に戻ると、新しい変更は無くなっている */
    @Test
    fun reviewsNewChanges() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42/files")
            waitForOne(hasContentDescription("Viewed"))
            onNodeWithText("All changes").performClick()
            waitForOne(hasText("1 commit"))
            onNodeWithText("Changes since your last review").performClick()
            waitForOne(hasText("2/2"))

            onNodeWithText("Changes since your last review").performClick()
            waitForOne(hasText("All changes"))
            onNodeWithText("All changes").performClick()
            waitForOne(hasText("Review"))
            onNodeWithText("Review").performClick()
            waitForOne(hasText("Approve"))
            onNodeWithText("Approve").performClick()
            onNodeWithText("Submit").performClick()

            waitForOne(hasContentDescription("Viewed"))
            onNodeWithText("All changes").performClick()
            waitForOne(hasText("No new commits"))
        }

    private fun commits() = commitsResponse(commitNode("old"), commitNode("head"), reviewed = reviewed)

    private companion object {
        const val FILES =
            """[{"filename": "Line.kt", "status": "modified", "additions": 1, "deletions": 0,
              "patch": "@@ -1,2 +1,3 @@\n fun draw() {\n+    val hanging = 2\n }"}]"""
        const val FILE =
            """{"data": {"repository": {"defaultBranchRef": {"name": "main"}, "commit0": {"oid": "head"},
              "content0": {"byteSize": 40, "isTruncated": false, "text": "fun draw() {\n    val hanging = 2\n}\n"}}}}"""
        const val ENTRIES =
            """{"data": {"repository": {"pullRequest": {
              "id": "a", "title": "差分を読みやすくする", "headRefOid": "head", "baseRefOid": "base",
              "baseRefName": "main", "viewerDidAuthor": false, "changedFiles": 1,
              "files": {"pageInfo": {"hasNextPage": false}, "nodes": [{"path": "Line.kt", "changeType": "MODIFIED"}]}
            }}}}"""
        const val GENERATED = """{"data": {"repository": {"object": {"f0": {"isGenerated": false}}}}}"""
        const val TARGET =
            """{"data": {"repository": {"pullRequest": {
              "id": "a", "headRefOid": "head", "author": {"__typename": "User", "login": "hana-k"},
              "viewerDidAuthor": false, "reviews": {"nodes": []}
            }}}}"""
        val TALKS = """{"data": {"repository": {"pullRequest": {"headRefOid": "head", "list": ${nodes()}}}}}"""
    }
}
