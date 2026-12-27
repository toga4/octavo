package dev.clomie.octavo

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.feature.discussion.discussionCommentNode
import dev.clomie.octavo.feature.discussion.discussionCommentsResponse
import dev.clomie.octavo.feature.discussion.discussionResponse
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test

/** Discussion を開いて書く、アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class DiscussionAppTest {
    private val replies = Records<String>()
    private val platform =
        FakePlatform(token = "token-1") { request ->
            val body = request.body.toByteArray().decodeToString()
            respond(
                when {
                    "addDiscussionComment" in body -> {
                        replies += body
                        """{"data": {"result": {"clientMutationId": null}}}"""
                    }

                    "comments(last: 30" in body -> {
                        discussionCommentsResponse(
                            nodes(discussionCommentNode("first", "<p>どの画面ですか</p>", replies = nodes())),
                        )
                    }

                    else -> {
                        discussionResponse()
                    }
                },
            )
        }

    /** Discussion の URL から開き、コメントに返事を書く */
    @Test
    fun repliesToComment() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/discussions/7")
            waitForOne(hasText("行番号の幅"))
            waitForOne(hasText("Reply"))
            onNodeWithText("Reply").performScrollTo().performClick()
            waitForOne(hasSetTextAction())
            onNode(hasSetTextAction()).performTextInput("差分の画面です")
            onNodeWithContentDescription("Send").performClick()

            waitForCondition {
                replies.all.any { """"replyToId":"first"""" in it && """"body":"差分の画面です"""" in it }
            }
            // 送り終えると、入力欄を閉じる
            waitForOne(hasText("Add a comment"))
        }
}
