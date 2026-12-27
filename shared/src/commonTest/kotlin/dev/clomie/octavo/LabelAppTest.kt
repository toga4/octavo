package dev.clomie.octavo

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.feature.issue.issueResponse
import dev.clomie.octavo.feature.issues.issuesResponse
import dev.clomie.octavo.feature.pull.pullResponse
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test

/** ラベルから一覧を開く、アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class LabelAppTest {
    private val searches = Records<String>()
    private val platform =
        FakePlatform(token = "token-1") { request ->
            val body = request.body.toByteArray().decodeToString()
            if ("search(" in body) searches += body
            respond(
                when {
                    "pullRequest(number" in body -> pullResponse(labels = nodes(BUG))
                    "issue(number" in body -> issueResponse(if (""""number":13""" in body) "二つ目" else "一つ目")
                    "is:issue" in body -> issuesResponse(number = 13, title = "二つ目の行")
                    "search(" in body -> """{"data": {"search": ${found()}}}"""
                    else -> REPOSITORY
                },
            )
        }

    /** Issue のラベルから Issue の一覧を開き、隣のタブで、同じラベルの PR に移る。戻ると、元の Issue を見せる */
    @Test
    fun findsIssuesAndPulls() =
        runComposeUiTest {
            openIssue()
            openLabel()
            waitForCondition { searches.all.any { "is:issue is:open $LABEL" in it } }

            // 数を読むと、タブの名前の後ろに付く
            onNodeWithText("PRs", substring = true).performClick()
            waitForCondition { searches.all.any { "is:pr is:open $LABEL" in it } }

            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("一つ目"))
        }

    /** PR のラベルからは、PR の一覧を開く */
    @Test
    fun findsPullsFromPull() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitForOne(hasText("bug"))
            onNodeWithText("bug").performClick()

            waitForCondition { searches.all.any { """is:pr is:open label:\"bug\"""" in it } }
            waitForOne(hasText("Open"))
        }

    /** 一覧から開いた別の Issue で、同じラベルを押しても、前の一覧で変えた絞り込みを引き継がない */
    @Test
    fun startsOverFromAnotherIssue() =
        runComposeUiTest {
            openIssue()
            openLabel()
            waitForOne(hasText("Open"))
            onNodeWithText("Open").performClick()
            waitForOne(hasText("All"))
            onNodeWithText("All").performClick()
            waitForCondition { searches.all.any { "is:issue $LABEL" in it } }
            waitForOne(hasText("二つ目の行"))
            onNodeWithText("二つ目の行").performClick()
            waitForOne(hasText("二つ目"))

            openLabel()
            waitForOne(hasText("Open"))

            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("二つ目"))
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("All"))
        }

    private fun ComposeUiTest.openIssue() {
        val container = AppContainer(platform)
        showApp(container)
        container.openLink("https://github.com/toga4/octavo/issues/12")
        waitForOne(hasText("一つ目"))
    }

    private fun ComposeUiTest.openLabel() {
        waitForOne(hasText("enhancement"))
        onNodeWithText("enhancement").performClick()
        waitForOne(hasText("二つ目の行"))
    }

    private companion object {
        const val BUG = """{"id": "label-2", "name": "bug", "color": "d73a4a"}"""

        /** 検索の文は、JSON の文字列の中に入る */
        const val LABEL = """label:\"enhancement\""""
        const val REPOSITORY =
            """{"data": {"repository": {"id": "R_1", "name": "octavo",
              "owner": {"__typename": "User", "login": "toga4", "avatarUrl": null},
              "viewerPermission": "ADMIN"}}}"""
    }
}
