package dev.clomie.octavo

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.feature.issues.issuesResponse
import dev.clomie.octavo.feature.pull.pullResponse
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test

/** 利用者が次に開く画面の内容を、開く前に読む */
@OptIn(ExperimentalTestApi::class)
abstract class PreloadAppTest {
    /** 届いた要求の、パスと本文 */
    private val requests = Records<String>()

    private val platform =
        FakePlatform(token = "token-1") { request ->
            val path = request.url.encodedPath
            val body = request.body.toByteArray().decodeToString()
            requests += "$path $body"
            respond(
                when {
                    path != "/graphql" -> "[]"
                    "is:issue" in body -> issuesResponse()
                    "is:pr" in body -> PULLS
                    else -> pullResponse()
                },
            )
        }

    @Test
    fun readsDiffWhileShowingOverview() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)

            container.openLink("https://github.com/toga4/octavo/pull/42")

            waitForOne(hasText("本文の文章"))
            waitForRequest("/pulls/42/files")
        }

    /** PR の一覧では、初めに見える行の状態も読む */
    @Test
    fun readsOtherListsWhileShowingInbox() =
        runComposeUiTest {
            showApp(AppContainer(platform))

            listOf("is:pr", "is:issue", "affiliations: [OWNER", "additions deletions").forEach { waitForRequest(it) }
        }

    private fun ComposeUiTest.waitForRequest(part: String) =
        waitForCondition("$part を含む要求が届いた") { requests.all.any { part in it } }

    private companion object {
        const val PULLS = """{"data": {"search": {"total": 1, "pageInfo": {"hasNextPage": false}, "nodes": [{
            "id": "a", "number": 42, "title": "差分を読みやすくする", "state": "OPEN", "isDraft": false,
            "updatedAt": "2026-01-02T03:04:05Z",
            "repository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"}},
            "reviewThreads": {"pageInfo": {"hasNextPage": false}, "nodes": []}
        }]}}}"""
    }
}
