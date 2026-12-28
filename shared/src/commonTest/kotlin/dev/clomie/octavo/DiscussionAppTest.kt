package dev.clomie.octavo

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.feature.discussion.discussionCommentNode
import dev.clomie.octavo.feature.discussion.discussionCommentsResponse
import dev.clomie.octavo.feature.discussion.discussionResponse
import dev.clomie.octavo.feature.discussions.discussionsResponse
import dev.clomie.octavo.feature.discussions.newDiscussionResponse
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test

/** Discussion を開いて書く、アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class DiscussionAppTest {
    private val replies = Records<String>()
    private val searches = Records<String>()
    private val creations = Records<String>()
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

                    "type: DISCUSSION" in body -> {
                        searches += body
                        discussionsResponse(title = "一覧の行")
                    }

                    "createDiscussion" in body || "discussionCategories(" in body || "{ id }" in body -> {
                        if ("createDiscussion" in body) creations += body
                        newDiscussionResponse(body)
                    }

                    "pullRequests(states: OPEN)" in body -> {
                        REPOSITORY
                    }

                    else -> {
                        discussionResponse(labels = nodes(LABEL))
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

    /** Discussion のラベルを押すと、そのラベルで絞った、同じリポジトリの一覧を開く */
    @Test
    fun opensListFromLabel() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/discussions/7")
            waitForOne(hasText("見た目"))
            onNodeWithText("見た目").performClick()

            waitForOne(hasText("一覧の行"))
            waitForCondition { searches.all.any { """is:open label:\"見た目\"""" in it } }
        }

    /** 一覧からカテゴリを選んで書き、作ったものを開く */
    @Test
    fun createsDiscussion() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/discussions")
            waitForOne(hasContentDescription("New discussion"))
            onNodeWithContentDescription("New discussion").performClick()
            waitForOne(hasText("💡 Ideas"))
            onNodeWithText("💡 Ideas").performClick()
            onNodeWithContentDescription("Title").performTextInput("配色を足したい")
            onNodeWithContentDescription("Description").performTextInput("暗い配色がほしい")
            waitForOne(hasContentDescription("Create discussion") and isEnabled())
            onNodeWithContentDescription("Create discussion").performClick()

            waitForCondition {
                creations.all.any { """"categoryId":"ideas"""" in it && """"title":"配色を足したい"""" in it }
            }
            waitForOne(hasText("行番号の幅"))
        }

    private companion object {
        const val LABEL = """{"id": "look", "name": "見た目", "color": "a2eeef"}"""
        const val REPOSITORY =
            """{"data": {"repository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"},
              "viewerPermission": "ADMIN", "hasProjectsEnabled": true, "hasDiscussionsEnabled": true, "discussions": {"totalCount": 3}}}}"""
    }
}
