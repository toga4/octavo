package dev.clomie.octavo

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.feature.issues.issuesResponse
import dev.clomie.octavo.feature.pull.pullResponse
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlinx.coroutines.awaitCancellation
import kotlin.test.Test
import kotlin.test.assertEquals

/** 利用者が次に開く画面の内容を、開く前に読む */
@OptIn(ExperimentalTestApi::class)
abstract class PreloadAppTest {
    /** 届いた要求の、パスと本文 */
    private val requests = Records<String>()

    private val platform =
        FakePlatform(token = "token-1") { request ->
            val path = request.url.encodedPath
            val body = request.body.toByteArray().decodeToString()
            val isAskedAgain = "search(" in body && requests.all.any { it == "$path $body" }
            requests += "$path $body"
            // 一覧の 2 回目からは答えない。タブを開いたときに見える題名は、先に読んだものだけになる
            if (isAskedAgain) awaitCancellation()
            respond(
                when {
                    path.endsWith("/files") -> PATCHES
                    path != "/graphql" -> "[]"
                    "is:issue" in body -> issuesResponse()
                    "is:pr" in body -> PULLS
                    "isGenerated" in body -> """{"data": {"repository": {"object": {}}}}"""
                    "viewerViewedState" in body -> ENTRIES
                    else -> pullResponse()
                },
            )
        }

    /** 差分のタブは、先に読んだ差分をそのまま見せる */
    @Test
    fun readsDiffWhileShowingOverview() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitForOne(hasText("本文の文章"))
            waitForRequest("/pulls/42/files")

            onNode(hasText("Files changed", substring = true) and isSelectable()).performClick()

            waitForOne(hasText("    val hanging = 2"))
            assertEquals(1, requests.all.count { "/pulls/42/files" in it })
        }

    /** PR の一覧では、初めに見える行の状態も読む。タブを開くと、先に読んだ一覧をそのまま見せる */
    @Test
    fun readsOtherListsWhileShowingInbox() =
        runComposeUiTest {
            showApp(AppContainer(platform))
            listOf("is:pr", "is:issue", "affiliations: [OWNER", "additions deletions").forEach { waitForRequest(it) }

            onNodeWithContentDescription("Pull requests").performClick()
            waitForOne(hasText("差分を読みやすくする"))
            onNodeWithContentDescription("Issues").performClick()
            waitForOne(hasText("一覧を足す"))
        }

    private fun ComposeUiTest.waitForRequest(part: String) =
        waitForCondition("$part を含む要求が届いた") { requests.all.any { part in it } }

    private companion object {
        const val ENTRIES = """{"data": {"repository": {"pullRequest": {
            "id": "a", "title": "差分を読みやすくする", "headRefOid": "head", "baseRefOid": "base", "baseRefName": "main",
            "viewerDidAuthor": true, "changedFiles": 1,
            "files": {"pageInfo": {"hasNextPage": false}, "nodes": [{"path": "DiffLine.kt"}]}
        }}}}"""
        const val PATCHES = """[{"filename": "DiffLine.kt", "status": "modified", "additions": 1, "deletions": 0,
            "patch": "@@ -1,2 +1,3 @@\n fun draw() {\n+    val hanging = 2\n }"}]"""
        const val PULLS = """{"data": {"search": {"total": 1, "pageInfo": {"hasNextPage": false}, "nodes": [{
            "id": "a", "number": 42, "title": "差分を読みやすくする", "state": "OPEN", "isDraft": false,
            "updatedAt": "2026-01-02T03:04:05Z",
            "repository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"}},
            "reviewThreads": {"pageInfo": {"hasNextPage": false}, "nodes": []}
        }]}}}"""
    }
}
