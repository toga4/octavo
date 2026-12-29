package dev.clomie.octavo

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test

/** ファイルの行を直してコミットする、アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class FileEditAppTest {
    /** main にコミットした後の内容 */
    private var text = "a()"
    private val platform =
        FakePlatform(token = "token-1") { request ->
            val body = request.body.toByteArray().decodeToString()
            respond(
                when {
                    "/git/blobs/" in request.url.encodedPath -> {
                        text
                    }

                    "createCommitOnBranch" in body -> {
                        if (""""branchName":"main"""" in body) text = "b()"
                        """{"data": {"result": {"commit": {"oid": "c0ffee2"}}}}"""
                    }

                    "createRef" in body -> {
                        """{"data": {"createRef": {"clientMutationId": null}}}"""
                    }

                    "refPrefix" in body -> {
                        """{"data": {"repository": {"id": "R_1", "refs": {"nodes": []}}}}"""
                    }

                    "latest: object" in body -> {
                        TIP
                    }

                    "pullRequestTemplates" in body -> {
                        TARGET
                    }

                    "compare(headRef" in body -> {
                        COMPARISON
                    }

                    "content0" in body -> {
                        """{"data": {"repository": {"defaultBranchRef": {"name": "main"}, "viewerPermission": "WRITE",
                          "isArchived": false, "commit0": {"oid": "c0ffee"}, "branch0": {"name": "main"},
                          "content0": {"byteSize": 3, "isTruncated": false, "text": "$text"}}}}"""
                    }

                    "viewer { login }" in body -> {
                        """{"data": {"viewer": {"login": "hana-k"}}}"""
                    }

                    else -> {
                        """{"data": {"search": ${found()}}}"""
                    }
                },
            )
        }

    /** 見ているブランチにコミットすると、直した後のファイルを見せる */
    @Test
    fun commitsToViewedBranch() =
        runComposeUiTest {
            showEditor()
            onNodeWithContentDescription("Code").performTextReplacement("b()")
            onNode(hasText("main").and(isSelectable())).performClick()
            onNodeWithContentDescription("Commit changes").performClick()

            // 入力欄にも同じ文字があるため、欄が閉じるのを先に待つ
            waitForNone(hasContentDescription("Code"))
            waitForOne(hasText("b()"))
        }

    /** 新しいブランチにコミットすると、PR を作る画面を開く。戻ると、ファイルに戻る */
    @Test
    fun createsPullFromNewBranch() =
        runComposeUiTest {
            showEditor()
            onNodeWithContentDescription("Code").performTextReplacement("b()")
            onNodeWithContentDescription("Commit changes").performClick()

            waitForOne(hasText("hana-k-patch-1"))
            waitForOne(hasText("Update App.kt"))
            onNodeWithContentDescription("Close").performClick()
            waitForOne(hasText("a()"))
        }

    private fun ComposeUiTest.showEditor() {
        val container = AppContainer(platform)
        showApp(container)
        container.openLink("https://github.com/toga4/octavo/blob/main/src/App.kt")
        waitForOne(hasText("a()"))
        onNodeWithText("a()").performClick()
        waitForOne(hasContentDescription("Edit"))
        onNodeWithContentDescription("Edit").performClick()
        waitForOne(hasContentDescription("Code"))
    }

    private companion object {
        const val TIP =
            """{"data": {"repository": {"ref": {"target": {"oid": "tip"}},
              "read": {"oid": "blob-1"}, "latest": {"oid": "blob-1"}}}}"""
        const val TARGET =
            """{"data": {"repository": {
              "id": "repository", "defaultBranchRef": {"name": "main"}, "pullRequestTemplates": []
            }}}"""
        val COMPARISON =
            """{"data": {"repository": {
              "ref": {"compare": {"aheadBy": 1, "commits": {"nodes": [{"message": "Update App.kt"}]}}},
              "pullRequests": ${nodes()}
            }}}"""
    }
}
