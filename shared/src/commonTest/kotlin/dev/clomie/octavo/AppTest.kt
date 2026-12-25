package dev.clomie.octavo

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilExactlyOneExists
import dev.clomie.octavo.feature.checks.checksResponse
import dev.clomie.octavo.feature.checks.job
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class AppTest {
    @Test
    fun copiesCodeAndOpensGitHub() =
        runComposeUiTest {
            val platform =
                FakePlatform { request ->
                    when (request.url.encodedPath) {
                        "/login/device/code" -> {
                            respond(
                                """{"device_code":"d","user_code":"ABCD-1234","verification_uri":"https://github.com/login/device","interval":5}""",
                            )
                        }

                        else -> {
                            respond("""{"error":"authorization_pending"}""")
                        }
                    }
                }
            setContent { App(AppContainer(platform)) }
            waitUntilExactlyOneExists(hasText("ABCD-1234"))

            onNodeWithText("コピーして GitHub へ").performClick()

            assertEquals(listOf("ABCD-1234"), platform.copied)
            assertEquals(listOf("https://github.com/login/device"), platform.opened)
        }

    @Test
    fun requestsNewCodeAfterSigningOut() =
        runComposeUiTest {
            var codes = 0
            val platform =
                FakePlatform { request ->
                    when (request.url.encodedPath) {
                        "/login/device/code" -> {
                            codes++
                            respond(
                                """{"device_code":"d","user_code":"CODE-$codes","verification_uri":"https://github.com/login/device","interval":0}""",
                            )
                        }

                        // 1 つ目のコードだけを承認する
                        "/login/oauth/access_token" -> {
                            val approved = """"access_token":"token-1""""
                            val slowDown = """"error":"slow_down","interval":60"""
                            val answer = if (codes == 1) approved else slowDown
                            respond("{$answer}")
                        }

                        else -> {
                            respond("{}")
                        }
                    }
                }
            setContent { App(AppContainer(platform)) }
            waitUntilExactlyOneExists(hasText("自分の PR", substring = true))
            onNodeWithContentDescription("設定").performClick()

            onNodeWithText("ログアウト").performClick()

            waitUntilExactlyOneExists(hasText("CODE-2"))
        }

    @Test
    fun signsOut() =
        runComposeUiTest {
            val platform = FakePlatform(token = "token-1") { respond("{}") }
            setContent { App(AppContainer(platform)) }
            waitUntilExactlyOneExists(hasText("自分の PR", substring = true))
            onNodeWithContentDescription("設定").performClick()

            onNodeWithText("ログアウト").performClick()

            waitUntilExactlyOneExists(hasText("Octavo"))
            assertNull(platform.tokenStore.token)
        }

    @Test
    fun opensPull() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    respond(if ("pullRequest(number" in body) PULL else PULLS)
                }
            setContent { App(AppContainer(platform)) }
            waitUntilExactlyOneExists(hasText("差分を読みやすくする"))

            onNodeWithText("差分を読みやすくする").performClick()
            waitUntilExactlyOneExists(hasText("本文の文章"))
            onNodeWithContentDescription("ブラウザで開く").performClick()

            assertEquals(listOf("https://github.com/toga4/octavo/pull/42"), platform.opened)
        }

    @Test
    fun opensDiffFromPull() =
        runComposeUiTest {
            val platform = platformWithDiff()
            val container = AppContainer(platform)
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitUntilExactlyOneExists(hasText("本文の文章"))

            onNodeWithText("差分").performClick()

            waitUntilExactlyOneExists(hasText("    val hanging = 2"))
            onNodeWithContentDescription("戻る").performClick()
            waitUntilExactlyOneExists(hasText("本文の文章"))
        }

    @Test
    fun copiesNotesForClaude() =
        runComposeUiTest {
            val platform = platformWithDiff()
            val container = AppContainer(platform)
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42/files")
            waitUntilExactlyOneExists(hasText("    val hanging = 2"))

            onNodeWithText("    val hanging = 2").performClick()
            onNodeWithContentDescription("コメント").performTextInput("名前で保存して。")
            onNodeWithText("追加").performClick()
            waitUntilExactlyOneExists(hasText("Claude 1"))
            onNodeWithText("Claude 1").performClick()
            onNodeWithText("コピーして Claude へ").performClick()

            assertEquals(
                listOf("In `DiffLine.kt` at line 2:\n```kt\n    val hanging = 2\n```\n名前で保存して。"),
                platform.copied,
            )
            onNodeWithContentDescription("閉じて差分に戻る").performClick()
            // 渡したコメントは数えないが、差分には残す
            waitUntilExactlyOneExists(hasText("Claude"))
            onNodeWithText("名前で保存して。").assertExists()
        }

    @Test
    fun opensDiffFromTalk() =
        runComposeUiTest {
            val container = AppContainer(platformWithDiff())
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitUntilExactlyOneExists(hasText("本文の文章"))

            onNode(SemanticsMatcher("会話を開く") { it.opens("未解決の会話") }).performClick()
            waitUntilExactlyOneExists(hasText("定数にしませんか?"))
            onNodeWithText("DiffLine.kt:2").performClick()

            waitUntilExactlyOneExists(hasText("    val hanging = 2"))
            onNodeWithContentDescription("戻る").performClick()
            waitUntilExactlyOneExists(hasText("定数にしませんか?"))
        }

    @Test
    fun copiesFailedCheckForClaude() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    when {
                        "oid statusCheckRollup" in body -> respond(checksResponse(job("lint", "FAILURE", jobId = 11)))
                        "files(first" in body -> respond(CHANGED_FILES)
                        request.url.encodedPath.endsWith("/annotations") -> respond(ANNOTATIONS)
                        else -> respond(PULL)
                    }
                }
            val container = AppContainer(platform)
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitUntilExactlyOneExists(hasText("本文の文章"))

            onNodeWithContentDescription("CI").performClick()
            waitUntilExactlyOneExists(hasText("長すぎる"))
            onNodeWithContentDescription("Claude に渡す").performClick()
            onNodeWithText("Claude 1").performClick()

            assertEquals(
                listOf(
                    "CI check `lint` failed in workflow `CI` at `DiffLine.kt` line 26:\n```text\n長すぎる\n```\n" +
                        "Log: https://github.com/toga4/octavo/actions/runs/5000/job/11",
                ),
                platform.copied,
            )
            onNodeWithContentDescription("戻る").performClick()
            waitUntilExactlyOneExists(hasText("本文の文章"))
        }

    @Test
    fun opensDiffFromChecks() =
        runComposeUiTest {
            val container = AppContainer(platformWithDiff())
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42/checks")
            waitUntilExactlyOneExists(hasText("長すぎる"))

            // 原因の行 (26) は、差分に出ている行の外にある。ファイルを開く
            onNodeWithText("DiffLine.kt:26").performClick()

            waitUntilExactlyOneExists(hasText("    val hanging = 2"))
            onNodeWithContentDescription("戻る").performClick()
            waitUntilExactlyOneExists(hasText("長すぎる"))
        }

    private fun SemanticsNode.opens(label: String) = config.getOrNull(SemanticsActions.OnClick)?.label == label

    private fun talks(vararg threads: String) =
        """{"data": {"repository": {"pullRequest": {"list": ${nodes(*threads)}}}}}"""

    private fun platformWithDiff() =
        FakePlatform(token = "token-1") { request ->
            val body = request.body.toByteArray().decodeToString()
            when {
                request.url.encodedPath.endsWith("/files") -> respond(PATCHES)
                request.url.encodedPath.endsWith("/annotations") -> respond(ANNOTATIONS)
                "oid statusCheckRollup" in body -> respond(checksResponse(job("lint", "FAILURE", jobId = 11)))
                "isGenerated" in body -> respond(GENERATED)
                "changeType" in body -> respond(ENTRIES)
                "files(first: 100, after" in body -> respond(CHANGED_FILES)
                "list: reviewThreads" in body -> respond(talks(THREAD))
                "list: " in body -> respond(talks())
                else -> respond(PULL)
            }
        }

    @Test
    fun opensLinkAfterSigningIn() =
        runComposeUiTest {
            val platform = FakePlatform { respond(PULL) }
            val container = AppContainer(platform)
            setContent { App(container) }

            container.openLink("https://github.com/toga4/octavo/pull/42")
            container.session.signIn("token-1")

            waitUntilExactlyOneExists(hasText("本文の文章"))
        }

    @Test
    fun opensUnsupportedLinkInBrowser() =
        runComposeUiTest {
            val platform = FakePlatform(token = "token-1") { respond("{}") }
            val container = AppContainer(platform)
            setContent { App(container) }

            container.openLink("https://github.com/toga4/octavo/issues/1")

            waitUntil { platform.opened == listOf("https://github.com/toga4/octavo/issues/1") }
        }

    protected companion object {
        const val PULLS = """
            {"data": {"search": {"pageInfo": {"hasNextPage": false}, "nodes": [{
              "id": "a", "number": 42, "title": "差分を読みやすくする", "isDraft": true,
              "updatedAt": "2026-01-02T03:04:05Z",
              "repository": {"name": "octavo", "owner": {"login": "toga4"}},
              "reviewThreads": {"pageInfo": {"hasNextPage": false}, "nodes": []}
            }]}, "nodes": []}}
        """
        const val THREAD = """{
          "id": "thread", "isResolved": false, "path": "DiffLine.kt", "diffSide": "RIGHT", "line": 2, "originalLine": 2,
          "comments": {"pageInfo": {"hasNextPage": false}, "nodes": [{
            "id": "comment", "createdAt": "2026-01-02T03:04:05Z", "bodyHTML": "定数にしませんか?",
            "isMinimized": false, "viewerCanUpdate": false, "diffHunk": "@@ -1,1 +1,2 @@\n fun a() {\n+    val hanging = 2"
          }]}
        }"""
        const val ENTRIES = """
            {"data": {"repository": {"pullRequest": {
              "id": "a", "title": "差分を読みやすくする", "headRefOid": "head", "baseRefOid": "base",
              "changedFiles": 1,
              "files": {"pageInfo": {"hasNextPage": false}, "nodes": [{"path": "DiffLine.kt", "changeType": "MODIFIED"}]}
            }}}}
        """
        const val ANNOTATIONS =
            """[{"path": "DiffLine.kt", "start_line": 26, "annotation_level": "failure", "message": "長すぎる"}]"""
        const val CHANGED_FILES =
            """{"data": {"repository": {"pullRequest": {"files":
              {"pageInfo": {"hasNextPage": false}, "nodes": [{"path": "DiffLine.kt"}]}}}}}"""
        const val GENERATED = """{"data": {"repository": {"object": {"f0": {"isGenerated": false}}}}}"""
        const val PATCHES = """
            [{"filename": "DiffLine.kt", "status": "modified", "additions": 1, "deletions": 0,
              "patch": "@@ -1,2 +1,3 @@\n fun draw() {\n+    val hanging = 2\n }"}]
        """
        const val PULL = """
            {"data": {"repository": {"pullRequest": {
              "id": "a", "title": "差分を読みやすくする", "bodyHTML": "本文の文章", "state": "OPEN", "isDraft": true,
              "createdAt": "2026-01-02T03:04:05Z", "additions": 1, "deletions": 2, "changedFiles": 3,
              "headRefName": "line-display", "baseRefName": "main", "viewerCanUpdate": true,
              "reviewThreads": {"pageInfo": {"hasNextPage": false}, "nodes": []},
              "commits": {"totalCount": 1}, "lastCommit": {"nodes": []}
            }}}}
        """
    }
}
