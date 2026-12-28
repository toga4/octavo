package dev.clomie.octavo

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.feature.project.DRAFT_ITEM
import dev.clomie.octavo.feature.project.HIDDEN_ITEM
import dev.clomie.octavo.feature.project.PROJECT_RESPONSE
import dev.clomie.octavo.feature.project.PULL_ITEM
import dev.clomie.octavo.feature.project.projectItemsResponse
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test
import kotlin.test.assertContains

/** Project を開く、アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class ProjectAppTest {
    private val changes = Records<String>()
    private var token = "token-1"
    private val platform by lazy {
        FakePlatform(token) { request ->
            val body = request.body.toByteArray().decodeToString()
            respond(
                when {
                    request.url.encodedPath == "/login/device/code" -> CODE
                    request.url.encodedPath == "/login/oauth/access_token" -> """{"access_token": "token-2"}"""
                    request.headers["Authorization"] != "Bearer token-2" -> MISSING_SCOPE
                    "mutation" in body -> change(body)
                    "items(first" in body -> projectItemsResponse(nodes(PULL_ITEM, HIDDEN_ITEM))
                    else -> PROJECT_RESPONSE
                },
            )
        }
    }

    private fun change(body: String): String {
        changes += body
        return if ("addProjectV2DraftIssue" in body) {
            """{"data": {"result": {"projectItem": $DRAFT_ITEM}}}"""
        } else {
            """{"data": {"result": {"clientMutationId": null}}}"""
        }
    }

    /** 前の版でログインしたトークンには、Project を読む許可が無い。開いただけでは頼まず、押したときに頼む */
    @Test
    fun opensAfterAddingScopes() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/orgs/nagi/projects/4/views/2")
            waitForOne(hasText("More access is needed on GitHub"))
            onNodeWithText("ABCD-1234").assertDoesNotExist()

            onNodeWithText("More access is needed on GitHub").performClick()
            waitForOne(hasText("ABCD-1234"))
            onNodeWithText("Copy and open GitHub").performClick()

            waitForOne(hasText("差分の見せ方"))
            // リンクが指す board の view で、値の無い列を選ぶ
            waitForOne(hasText("View 2"))
            waitForOne(hasText("No Status 2"))
            onNodeWithText("No Status 2").performClick()
            waitForOne(hasText("行番号"))
            onNodeWithText("行番号").performClick()
            waitForOne(hasContentDescription("Back"))
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("View 2"))
        }

    /** board で見ている列に、下書きを足す */
    @Test
    fun addsDraftToShownColumn() =
        runComposeUiTest {
            token = "token-2"
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/orgs/nagi/projects/4/views/2")
            waitForOne(hasText("Done 0"))
            onNodeWithText("Done 0").performClick()
            waitForIdle()

            onNodeWithContentDescription("New draft").performClick()
            waitForOne(hasContentDescription("Title"))
            onNodeWithContentDescription("Title").performTextInput("下書き")
            onNodeWithContentDescription("Add draft").performClick()

            waitForOne(hasText("Done 1"))
            waitForOne(hasText("下書き"))
            waitForCondition { changes.all.size == 2 }
            assertContains(changes.all[0], """"projectId":"project","title":"下書き"""")
            assertContains(
                changes.all[1],
                """"itemId":"draft","fieldId":"status","value":{"singleSelectOptionId":"done"}""",
            )
        }

    private companion object {
        const val CODE = """{"device_code": "d", "user_code": "ABCD-1234",
            "verification_uri": "https://github.com/login/device", "interval": 1}"""
        const val MISSING_SCOPE =
            """{"errors": [{"type": "INSUFFICIENT_SCOPES", "message": "read:project is required"}]}"""
    }
}
