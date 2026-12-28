package dev.clomie.octavo

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.feature.issues.issuesResponse
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlinx.coroutines.awaitCancellation
import kotlin.test.Test

/** 一覧で読んだ題名を、開いた画面で初めから見せる */
@OptIn(ExperimentalTestApi::class)
class TitleAppTest {
    /** Issue の中身を読む問い合わせには、いつまでも答えない */
    private val platform =
        FakePlatform(token = "token-1") { request ->
            val body = request.body.toByteArray().decodeToString()
            when {
                "issue(number" in body -> awaitCancellation()
                "is:issue" in body -> respond(issuesResponse(number = 13, title = "一覧で読んだ題名"))
                "search(" in body -> respond("""{"data": {"search": ${found()}}}""")
                else -> respond("[]")
            }
        }

    @Test
    fun showsTitleBeforeLoading() =
        runComposeUiTest {
            showApp(AppContainer(platform))
            waitForOne(hasText("No notifications", substring = true))
            onNodeWithContentDescription("Issues").performClick()
            waitForOne(hasText("一覧で読んだ題名"))
            onNodeWithText("一覧で読んだ題名").performClick()

            // 一覧の行と違い、上のバーに、リポジトリと番号が出る
            waitForOne(hasText("#13", substring = true))
            waitForOne(hasText("一覧で読んだ題名"))
        }
}
