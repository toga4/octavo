package dev.clomie.octavo

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.actions.jobResponse
import dev.clomie.octavo.core.actions.jobsResponse
import dev.clomie.octavo.core.actions.runResponse
import dev.clomie.octavo.core.actions.stepResponse
import dev.clomie.octavo.core.checks.checksResponse
import dev.clomie.octavo.core.checks.job
import dev.clomie.octavo.core.release.ASSETS
import dev.clomie.octavo.core.release.releaseNode
import dev.clomie.octavo.core.release.releaseResponse
import dev.clomie.octavo.core.release.releasesResponse
import dev.clomie.octavo.feature.issue.issueResponse
import dev.clomie.octavo.feature.issue.statusResponse
import dev.clomie.octavo.feature.issues.issueStatusesResponse
import dev.clomie.octavo.feature.issues.issuesResponse
import dev.clomie.octavo.feature.issues.newIssueResponse
import dev.clomie.octavo.feature.pull.MergeAnswer
import dev.clomie.octavo.feature.pull.pullResponse
import dev.clomie.octavo.feature.pull.reviewRule
import dev.clomie.octavo.feature.recheck.commitNode
import dev.clomie.octavo.feature.recheck.commitsResponse
import dev.clomie.octavo.feature.repositories.repositoriesResponse
import dev.clomie.octavo.feature.repositories.repositoryNode
import dev.clomie.octavo.feature.repositories.statusNode
import dev.clomie.octavo.feature.repositories.statusesResponse
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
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
            waitForOne(hasText("ABCD-1234"))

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
            waitForOne(hasText("自分の PR", substring = true))
            onNodeWithContentDescription("設定").performClick()

            onNodeWithText("ログアウト").performClick()

            waitForOne(hasText("CODE-2"))
        }

    @Test
    fun signsOut() =
        runComposeUiTest {
            val platform = FakePlatform(token = "token-1") { respond("{}") }
            setContent { App(AppContainer(platform)) }
            waitForOne(hasText("自分の PR", substring = true))
            onNodeWithContentDescription("設定").performClick()

            onNodeWithText("ログアウト").performClick()

            waitForOne(hasText("Octavo"))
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
            waitForOne(hasText("差分を読みやすくする"))

            onNodeWithText("差分を読みやすくする").performClick()
            waitForOne(hasText("本文の文章"))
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
            waitForOne(hasText("本文の文章"))

            onNodeWithText("差分").performClick()

            waitForOne(hasText("    val hanging = 2"))
            onNodeWithContentDescription("戻る").performClick()
            waitForOne(hasText("本文の文章"))
        }

    /** 概要のコミットの数から、1 つのコミットの差分まで進む */
    @Test
    fun opensCommitFromPull() =
        runComposeUiTest {
            val container = AppContainer(platformWithDiff())
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitForOne(hasText("本文の文章"))

            onNode(hasText("3") and hasClickAction()).performClick()
            waitForOne(hasText("abc1234 の題名"))
            onNodeWithText("abc1234 の題名").performClick()

            waitForOne(hasText("    val hanging = 2"))
            onNodeWithContentDescription("確認済み").assertDoesNotExist()
        }

    /** 渡したコメントの行がどう直ったかを、自分の PR の差分の見出しから開く */
    @Test
    fun opensRecheckFromDiff() =
        runComposeUiTest {
            val platform = platformWithDiff()
            val container = AppContainer(platform)
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42/files")
            waitForOne(hasText("    val hanging = 2"))
            onNodeWithText("    val hanging = 2").performClick()
            onNodeWithContentDescription("コメント").performTextInput("名前で保存して。")
            onNodeWithText("追加").performClick()
            waitForOne(hasText("Claude 1"))
            onNodeWithText("Claude 1").performClick()
            waitForOne(hasText("Claude 2"))
            onNodeWithText("Claude 2").performClick()
            onNodeWithContentDescription("閉じて差分に戻る").performClick()
            waitForOne(hasText("再確認"))

            onNodeWithText("再確認").performClick()
            waitForOne(hasContentDescription("行は変わっていない"))
            onNodeWithContentDescription("もう一度渡す").performClick()

            assertEquals(NOTE_MESSAGE, platform.copied.last())
        }

    @Test
    fun copiesNotesForClaude() =
        runComposeUiTest {
            val platform = platformWithDiff()
            val container = AppContainer(platform)
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42/files")
            waitForOne(hasText("    val hanging = 2"))

            onNodeWithText("    val hanging = 2").performClick()
            onNodeWithContentDescription("コメント").performTextInput("名前で保存して。")
            onNodeWithText("追加").performClick()
            waitForOne(hasText("Claude 1"))
            onNodeWithText("Claude 1").performClick()
            // CI の失敗も、初めから一緒に渡す
            waitForOne(hasText("Claude 2"))
            onNodeWithText("Claude 2").performClick()
            assertEquals(listOf("$NOTE_MESSAGE\n\n$FAILURE_MESSAGE"), platform.copied)
            onNodeWithContentDescription("コピーした").assertExists()

            onNodeWithContentDescription("CI の失敗も渡す").performClick()
            onNodeWithContentDescription("コピーした").assertDoesNotExist()
            onNodeWithText("Claude 1").performClick()
            assertEquals(NOTE_MESSAGE, platform.copied.last())
            onNodeWithContentDescription("閉じて差分に戻る").performClick()
            // 渡したコメントは数えないが、差分には残す
            waitForOne(hasText("Claude"))
            onNodeWithText("名前で保存して。").assertExists()
        }

    @Test
    fun opensDiffFromTalk() =
        runComposeUiTest {
            val container = AppContainer(platformWithDiff())
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitForOne(hasText("本文の文章"))

            onNode(SemanticsMatcher("会話を開く") { it.opens("未解決の会話") }).performClick()
            waitForOne(hasText("定数にしませんか?"))
            onNodeWithText("DiffLine.kt:2").performClick()

            waitForOne(hasText("    val hanging = 2"))
            waitForOne(hasContentDescription("差分の中の会話"))
            // 差分でも、行の下に同じ会話を見せる
            waitForOne(hasText("定数にしませんか?"))
            onNodeWithContentDescription("戻る").performClick()
            waitForOne(hasText("すべて 1"))
            waitForOne(hasText("定数にしませんか?"))
        }

    /** 会話を解決すると、GitHub から読み直して、概要の未解決の数も減らす */
    @Test
    fun countsResolvedTalk() =
        runComposeUiTest {
            var isResolved = false
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    if ("resolveReviewThread(" in body) isResolved = true
                    respond(
                        when {
                            "list: reviewThreads" in body -> {
                                talks(THREAD.replace("\"isResolved\": false", "\"isResolved\": $isResolved"))
                            }

                            "list: " in body -> {
                                talks()
                            }

                            else -> {
                                pullResponse(merge = MergeAnswer(unresolvedCount = if (isResolved) 0 else 1))
                            }
                        },
                    )
                }
            val container = AppContainer(platform)
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42")
            val count = SemanticsMatcher("未解決の数") { it.opens("未解決の会話") }
            waitForOne(count and hasText("1"))
            waitForOne(hasText("未解決 1"))
            waitForIdle()

            // 小さい画面では、会話の数と会話が同時に入らない
            val list = onNode(hasScrollToNodeAction())
            list.performScrollToNode(hasText("定数にしませんか?"))
            onNodeWithText("解決").performClick()
            waitForOne(hasText("未解決 0"))
            list.performScrollToIndex(0)

            waitForOne(count and hasText("0"))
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
            waitForOne(hasText("本文の文章"))

            onNodeWithContentDescription("CI").performClick()
            waitForOne(hasText("長すぎる"))
            onNodeWithContentDescription("Claude に渡す").performClick()
            onNodeWithText("Claude 1").performClick()

            assertEquals(
                listOf(FAILURE_MESSAGE),
                platform.copied,
            )
            onNodeWithContentDescription("戻る").performClick()
            waitForOne(hasText("本文の文章"))
        }

    @Test
    fun copiesFailedCheckWithNotes() =
        runComposeUiTest {
            val platform = platformWithDiff()
            val container = AppContainer(platform)
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42/files")
            waitForOne(hasText("    val hanging = 2"))
            onNodeWithText("    val hanging = 2").performClick()
            onNodeWithContentDescription("コメント").performTextInput("名前で保存して。")
            onNodeWithText("追加").performClick()
            waitForOne(hasText("Claude 1"))

            container.openLink("https://github.com/toga4/octavo/pull/42/checks")
            waitForOne(hasText("長すぎる"))
            onNodeWithContentDescription("Claude に渡す").performClick()
            onNodeWithText("Claude 2").performClick()

            assertEquals(listOf("$NOTE_MESSAGE\n\n$FAILURE_MESSAGE"), platform.copied)
        }

    @Test
    fun opensDiffFromChecks() =
        runComposeUiTest {
            val container = AppContainer(platformWithDiff())
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42/checks")
            waitForOne(hasText("長すぎる"))

            // 原因の行 (26) は、差分に出ている行の外にある。ファイルを開く
            onNodeWithText("DiffLine.kt:26").performClick()

            waitForOne(hasText("    val hanging = 2"))
            onNodeWithContentDescription("戻る").performClick()
            waitForOne(hasText("長すぎる"))
        }

    /** マージできない理由から会話へ移り、鍵を開けてマージする */
    @Test
    fun mergesPull() =
        runComposeUiTest {
            var isMerged = false
            val merges = mutableListOf<String>()
            val answer =
                MergeAnswer(
                    "BLOCKED",
                    canMergeAsAdmin = true,
                    unresolvedCount = 1,
                    rules = listOf(reviewRule(approvals = 0, requiresResolution = true)),
                )
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    when {
                        request.method == HttpMethod.Put -> {
                            merges += body
                            isMerged = true
                            respond("""{"status": "merged", "details": {"message": "Pull request was merged."}}""")
                        }

                        "list: " in body -> {
                            respond(talks())
                        }

                        else -> {
                            respond(pullResponse(state = if (isMerged) "MERGED" else "OPEN", merge = answer))
                        }
                    }
                }
            val container = AppContainer(platform)
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitForOne(hasContentDescription("マージ"))

            onNodeWithContentDescription("マージ").performClick()
            waitForOne(hasText("未解決 1"))
            onNodeWithText("未解決 1").performClick()
            waitForOne(hasText("未解決 0") and isSelected())
            onNodeWithContentDescription("ルールを bypass する").performClick()
            onNodeWithContentDescription("マージ").performClick()
            waitForOne(hasText(" へマージ"))
            onNodeWithText(" へマージ").performClick()

            waitForOne(hasText("Merged"))
            assertEquals(listOf("""{"sha":"head","merge_method":"merge","bypass_rules":true}"""), merges)
        }

    private fun SemanticsNode.opens(label: String) = config.getOrNull(SemanticsActions.OnClick)?.label == label

    private fun talks(vararg threads: String) =
        """{"data": {"repository": {"pullRequest": {"headRefOid": "head", "list": ${nodes(*threads)}}}}}"""

    private fun platformWithDiff() =
        FakePlatform(token = "token-1") { request ->
            val body = request.body.toByteArray().decodeToString()
            when {
                request.url.encodedPath.endsWith("/files") -> respond(PATCHES)
                request.url.encodedPath.endsWith("/commits/abc1234") -> respond(COMMIT)
                "messageHeadline" in body -> respond(commitsResponse(commitNode("abc1234")))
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

    /** CI の画面から失敗したジョブのログを開き、そのジョブを含む実行の画面へ移る */
    @Test
    fun opensLogAndRunFromChecks() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val path = request.url.encodedPath
                    val body = request.body.toByteArray().decodeToString()
                    when {
                        request.url.host == BLOB_HOST -> serveFile(request, JOB_LOG.encodeToByteArray())
                        path.endsWith("/logs") -> redirectToBlob()
                        path.endsWith("/annotations") -> respond(ANNOTATIONS)
                        path.endsWith("/runs/5000/jobs") -> respond(jobsResponse(jobResponse(11, "lint", "failure")))
                        path.endsWith("/jobs/11") -> respond(jobResponse(11, "lint", "failure", steps = JOB_STEP))
                        path.endsWith("/runs/5000") -> respond(runResponse(conclusion = "failure"))
                        "oid statusCheckRollup" in body -> respond(checksResponse(job("lint", "FAILURE", jobId = 11)))
                        "files(first" in body -> respond(CHANGED_FILES)
                        else -> respond("""{"data": {"repository": {"object": null}, "nodes": []}}""")
                    }
                }
            val container = AppContainer(platform)
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/pull/42/checks")
            waitForOne(hasText("長すぎる"))

            onNodeWithContentDescription("ログ全文").performClick()
            waitForOne(hasText("Error: 行が長すぎる"))
            onNodeWithContentDescription("そのほか").performClick()
            onNodeWithText("実行の全体を見る").performClick()

            waitForOne(hasText("長い行の見せ方を選べるようにする"))
            // 実行の画面から同じジョブを開き、また実行の画面へ移ると、重ねずに戻る
            onNodeWithText("lint").performClick()
            waitForOne(hasText("Error: 行が長すぎる"))
            onNodeWithContentDescription("そのほか").performClick()
            onNodeWithText("実行の全体を見る").performClick()
            waitForOne(hasText("長い行の見せ方を選べるようにする"))
            onNodeWithContentDescription("戻る").performClick()
            waitForOne(hasText("Error: 行が長すぎる"))
        }

    /** 下のタブからリポジトリを開いて固定し、Actions の一覧から 1 回の実行へ移る */
    @Test
    fun opensRunFromRepositories() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val path = request.url.encodedPath
                    val body = request.body.toByteArray().decodeToString()
                    respond(
                        when {
                            path.endsWith("/runs/5000/jobs") -> {
                                jobsResponse(jobResponse(11, "lint"))
                            }

                            path.endsWith("/runs/5000") -> {
                                runResponse()
                            }

                            path.endsWith("/actions/runs") -> {
                                """{"workflow_runs": [${runResponse()}]}"""
                            }

                            "repositories(" in body -> {
                                repositoriesResponse(repositoryNode("toga4", "octavo"))
                            }

                            "latestRelease" in body -> {
                                statusesResponse(
                                    statusNode("toga4/octavo", version = "v0.1.202"),
                                )
                            }

                            "associatedPullRequests" in body -> {
                                """{"data": {"repository": {"object": null}}}"""
                            }

                            "annotationLevel" in body -> {
                                """{"data": {"nodes": []}}"""
                            }

                            "repository(owner" in body -> {
                                REPOSITORY
                            }

                            else -> {
                                """{"data": {"search": ${nodes()}}}"""
                            }
                        },
                    )
                }
            val container = AppContainer(platform)
            setContent { App(container) }
            waitForOne(hasContentDescription("リポジトリ"))

            onNodeWithContentDescription("リポジトリ").performClick()
            waitForOne(hasText("v0.1.202"))
            onNodeWithText("toga4/octavo").performClick()
            waitForOne(hasContentDescription("一覧の上に固定する"))
            onNodeWithContentDescription("一覧の上に固定する").performClick()
            waitForOne(hasText("長い行の見せ方を選べるようにする"))
            onNodeWithText("長い行の見せ方を選べるようにする").performClick()
            waitForOne(hasText("lint"))
            repeat(2) { onNodeWithContentDescription("戻る").performClick() }

            waitForOne(hasContentDescription("上に固定している"))
        }

    @Test
    fun opensActionsLink() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val isRest = request.url.encodedPath.endsWith("/actions/runs")
                    respond(if (isRest) """{"workflow_runs": [${runResponse()}]}""" else REPOSITORY)
                }
            val container = AppContainer(platform)
            setContent { App(container) }

            container.openLink("https://github.com/toga4/octavo/actions")

            waitForOne(hasText("長い行の見せ方を選べるようにする"))
            onNodeWithContentDescription("ブラウザで開く").performClick()
            assertEquals(listOf("https://github.com/toga4/octavo/actions"), platform.opened)
        }

    /** Releases のリンクから一覧を開き、1 つの Release へ移って、ファイルを端末に保存する */
    @Test
    fun savesReleaseFile() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val path = request.url.encodedPath
                    val body = request.body.toByteArray().decodeToString()
                    if ("/releases/assets/" in path) {
                        val location = headersOf(HttpHeaders.Location, "https://blob.example.com/octavo.apk")
                        return@FakePlatform respond("", HttpStatusCode.Found, location)
                    }
                    respond(
                        when {
                            path.endsWith("/assets") -> {
                                ASSETS
                            }

                            "descriptionHTML" in body -> {
                                releaseResponse(
                                    if ("v0.1.200" in body) "v0.1.200" else "v0.1.202",
                                )
                            }

                            "shortDescriptionHTML" in body -> {
                                releasesResponse(releaseNode("v0.1.200"))
                            }

                            "releases(" in body -> {
                                """{"data": {"repository": {"releases": {"nodes": []}}}}"""
                            }

                            else -> {
                                REPOSITORY
                            }
                        },
                    )
                }
            val container = AppContainer(platform)
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/releases")
            waitForOne(hasText("v0.1.200"))
            onNodeWithText("octavo.apk").assertExists()

            onNodeWithText("v0.1.200").performClick()
            waitForOne(hasText("ファイル"))
            onNodeWithText("octavo.apk").performClick()

            waitForOne(hasContentDescription("保存した"))
            assertEquals(
                listOf("https://blob.example.com/octavo.apk" to "octavo.apk"),
                platform.downloadService.started,
            )
        }

    /** Actions の一覧の ▷ から、ブランチを選んで手動で実行し、始めた実行の画面を開く */
    @Test
    fun startsWorkflow() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val path = request.url.encodedPath
                    val body = request.body.toByteArray().decodeToString()
                    respond(
                        when {
                            path.endsWith("/dispatches") -> """{"workflow_run_id": 5000}"""
                            path.endsWith("/runs/5000/jobs") -> jobsResponse(jobResponse(11, "lint"))
                            path.endsWith("/runs/5000") -> runResponse()
                            path.endsWith("/actions/runs") -> """{"workflow_runs": []}"""
                            path.endsWith("/actions/workflows") -> WORKFLOWS
                            "refs(" in body -> BRANCHES
                            "annotationLevel" in body -> """{"data": {"nodes": []}}"""
                            "associatedPullRequests" in body -> """{"data": {"repository": {"object": null}}}"""
                            "object(expression" in body -> WORKFLOW_FILES
                            else -> REPOSITORY
                        },
                    )
                }
            val container = AppContainer(platform)
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/actions")
            waitForOne(hasContentDescription("手動で実行"))

            onNodeWithContentDescription("手動で実行").performClick()
            waitForOne(hasText("main で実行"))
            onNodeWithText("main").performClick()
            waitForOne(hasText("wide"))
            onNodeWithText("wide").performClick()
            waitForOne(hasText("wide で実行"))
            onNodeWithText("wide で実行").assertIsNotEnabled()
            onNodeWithContentDescription("変更の説明").performTextInput("直した")
            waitForOne(hasText("wide で実行").and(isEnabled()))
            onNodeWithText("wide で実行").performClick()

            waitForOne(hasText("lint"))
            onNodeWithText("wide で実行").assertDoesNotExist()
        }

    @Test
    fun opensLinkAfterSigningIn() =
        runComposeUiTest {
            val platform = FakePlatform { respond(PULL) }
            val container = AppContainer(platform)
            setContent { App(container) }

            container.openLink("https://github.com/toga4/octavo/pull/42")
            container.session.signIn("token-1")

            waitForOne(hasText("本文の文章"))
        }

    /** Issue から、つながっている PR と親の Issue へ移る */
    @Test
    fun opensIssue() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    respond(
                        when {
                            "issue(number" !in body -> PULL
                            "planningStatuses" in body -> statusResponse()
                            """"number":7""" in body -> issueResponse(title = "親の Issue")
                            else -> issueResponse()
                        },
                    )
                }
            val container = AppContainer(platform)
            setContent { App(container) }
            container.openLink("https://github.com/toga4/octavo/issues/12#issuecomment-1")
            waitForOne(hasText("In progress"))

            onNodeWithText("#42").performClick()
            waitForOne(hasText("差分を読みやすくする"))
            onNodeWithContentDescription("戻る").performClick()
            waitForOne(hasText("In progress"))
            onNodeWithText("#7").performClick()
            waitForOne(hasText("親の Issue"))
            onNodeWithContentDescription("ブラウザで開く").performClick()

            assertEquals(listOf("https://github.com/toga4/octavo/issues/7"), platform.opened)
        }

    /** 一覧から Issue を作り、その画面を開く。書いている間は、下のタブを隠す */
    @Test
    fun createsIssue() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    val isWriting = "createIssue" in body || "issueTemplates" in body || "repositories(" in body
                    respond(if (isWriting) newIssueResponse(body) else homeResponse(body, issueTitle = "色が遅れる"))
                }
            setContent { App(AppContainer(platform)) }
            waitForOne(hasText("差分を読みやすくする"))
            onNodeWithContentDescription("Issue").performClick()

            onNodeWithContentDescription("Issue を作る").performClick()
            onNodeWithContentDescription("PR").assertDoesNotExist()
            onNodeWithText("リポジトリ").performClick()
            waitForOne(hasText("toga4/octavo"))
            onNodeWithText("toga4/octavo").performClick()
            waitForOne(hasText("不具合"))
            onNodeWithContentDescription("題名").performTextInput("色が遅れる")
            onNodeWithContentDescription("Issue を作る").performClick()
            waitForOne(hasText("In progress"))
            onNodeWithText("色が遅れる").assertExists()

            onNodeWithContentDescription("戻る").performClick()
            waitForOne(hasContentDescription("PR"))
        }

    /** 下のタブで切り替えて戻っても、それぞれの一覧で選んだ種類を保つ */
    @Test
    fun switchesBetweenPullsAndIssues() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    respond(homeResponse(body))
                }
            setContent { App(AppContainer(platform)) }
            waitForOne(hasText("差分を読みやすくする"))
            onNodeWithText("レビュー依頼", substring = true).performClick()

            onNodeWithContentDescription("Issue").performClick()
            waitForOne(hasContentDescription("In review"))
            onNodeWithText("一覧を足す").performClick()
            waitForOne(hasText("In progress"))
            // 下のタブは、一覧だけに出す
            onNodeWithContentDescription("PR").assertDoesNotExist()
            onNodeWithContentDescription("戻る").performClick()
            waitForOne(hasContentDescription("In review"))
            onNodeWithContentDescription("PR").performClick()

            waitForOne(hasText("レビュー依頼", substring = true) and isSelected())
        }

    /** PR と Issue の一覧と、Issue の画面の応答 */
    private fun homeResponse(
        body: String,
        issueTitle: String = "一覧を足す",
    ): String {
        val asksStatus = "planningStatuses" in body
        return when {
            "issue(number" in body -> if (asksStatus) statusResponse() else issueResponse(issueTitle)
            "is:issue" in body -> issuesResponse()
            asksStatus -> issueStatusesResponse()
            else -> PULLS
        }
    }

    @Test
    fun opensUnsupportedLinkInBrowser() =
        runComposeUiTest {
            val platform = FakePlatform(token = "token-1") { respond("{}") }
            val container = AppContainer(platform)
            setContent { App(container) }

            container.openLink("https://github.com/toga4/octavo/discussions/1")

            waitForCondition { platform.opened == listOf("https://github.com/toga4/octavo/discussions/1") }
        }

    protected companion object {
        const val PULLS = """
            {"data": {"search": {"pageInfo": {"hasNextPage": false}, "nodes": [{
              "id": "a", "number": 42, "title": "差分を読みやすくする", "isDraft": true,
              "updatedAt": "2026-01-02T03:04:05Z",
              "repository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"}},
              "reviewThreads": {"pageInfo": {"hasNextPage": false}, "nodes": []}
            }]}, "nodes": []}}
        """
        const val THREAD = """{
          "id": "thread", "isResolved": false, "viewerCanReply": true, "viewerCanResolve": true, "viewerCanUnresolve": false,
          "path": "DiffLine.kt", "diffSide": "RIGHT", "line": 2, "originalLine": 2,
          "comments": {"pageInfo": {"hasNextPage": false}, "nodes": [{
            "id": "comment", "createdAt": "2026-01-02T03:04:05Z", "bodyHTML": "定数にしませんか?",
            "isMinimized": false, "viewerCanUpdate": false, "viewerDidAuthor": true, "viewerCanReact": true, "diffHunk": "@@ -1,1 +1,2 @@\n fun a() {\n+    val hanging = 2"
          }]}
        }"""
        const val ENTRIES = """
            {"data": {"repository": {"pullRequest": {
              "id": "a", "title": "差分を読みやすくする", "headRefOid": "head", "baseRefOid": "base", "viewerDidAuthor": true,
              "changedFiles": 1,
              "files": {"pageInfo": {"hasNextPage": false}, "nodes": [{"path": "DiffLine.kt", "changeType": "MODIFIED"}]}
            }}}}
        """
        const val NOTE_MESSAGE = "In `DiffLine.kt` at line 2:\n```kt\n    val hanging = 2\n```\n名前で保存して。"
        const val FAILURE_MESSAGE =
            "CI check `lint` failed in workflow `CI` at `DiffLine.kt` line 26:\n```text\n長すぎる\n```\n" +
                "Log: https://github.com/toga4/octavo/actions/runs/5000/job/11"
        const val ANNOTATIONS =
            """[{"path": "DiffLine.kt", "start_line": 26, "annotation_level": "failure", "message": "長すぎる"}]"""
        const val CHANGED_FILES =
            """{"data": {"repository": {"pullRequest": {"files":
              {"pageInfo": {"hasNextPage": false}, "nodes": [{"path": "DiffLine.kt"}]}}}}}"""
        const val REPOSITORY =
            """{"data": {"repository": {"name": "octavo",
              "owner": {"__typename": "User", "login": "toga4", "avatarUrl": null},
              "viewerPermission": "ADMIN"}}}"""
        val BRANCHES = """{"data": {"repository": {"refs": ${nodes("""{"name": "wide"}""")}}}}"""
        const val WORKFLOWS =
            """{"workflows": [{"id": 1, "name": "Release", "path": ".github/workflows/release.yaml",
              "state": "active"}]}"""
        const val WORKFLOW_FILES =
            """{"data": {"repository": {"defaultBranchRef": {"name": "main"}, "object": {"entries": [
              {"name": "release.yaml", "object": {"text":
              "name: Release\non: {workflow_dispatch: {inputs: {note: {description: 変更の説明, required: true}}}}"}}
              ]}}}}"""
        val JOB_STEP = stepResponse(1, "Run ./gradlew lint", "failure")
        const val JOB_LOG =
            "2026-01-01T00:00:10.0Z ##[group]Run ./gradlew lint\n" +
                "2026-01-01T00:00:10.0Z ##[endgroup]\n" +
                "2026-01-01T00:00:20.0Z ##[error]行が長すぎる\n"
        const val GENERATED = """{"data": {"repository": {"object": {"f0": {"isGenerated": false}}}}}"""
        const val PATCHES = """
            [{"filename": "DiffLine.kt", "status": "modified", "additions": 1, "deletions": 0,
              "patch": "@@ -1,2 +1,3 @@\n fun draw() {\n+    val hanging = 2\n }"}]
        """
        const val COMMIT =
            """{"sha": "abc1234", "node_id": "commit-1", "commit": {"message": "題名"}, "parents": [], "files": $PATCHES}"""
        val PULL = pullResponse(isDraft = true)
    }
}
