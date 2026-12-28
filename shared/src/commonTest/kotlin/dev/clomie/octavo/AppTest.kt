package dev.clomie.octavo

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import dev.clomie.octavo.core.commit.commitNode
import dev.clomie.octavo.core.commit.commitsResponse
import dev.clomie.octavo.core.github.Credentials
import dev.clomie.octavo.core.settings.AppTheme
import dev.clomie.octavo.core.timeline.ActivityKind
import dev.clomie.octavo.core.timeline.happenedNode
import dev.clomie.octavo.core.timeline.issueTimelineResponse
import dev.clomie.octavo.core.timeline.timelineResponse
import dev.clomie.octavo.feature.inbox.threadNode
import dev.clomie.octavo.feature.issue.issueResponse
import dev.clomie.octavo.feature.issue.statusResponse
import dev.clomie.octavo.feature.issues.issueStatusesResponse
import dev.clomie.octavo.feature.issues.issuesResponse
import dev.clomie.octavo.feature.issues.newIssueResponse
import dev.clomie.octavo.feature.pull.MergeAnswer
import dev.clomie.octavo.feature.pull.pullResponse
import dev.clomie.octavo.feature.pull.reviewRule
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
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
            showApp(AppContainer(platform))
            waitForOne(hasText("ABCD-1234"))

            onNodeWithText("Copy and open GitHub").performClick()

            assertEquals(listOf("ABCD-1234"), platform.copied)
            assertEquals(listOf("https://github.com/login/device"), platform.opened)
        }

    /** 期限の切れたトークンを保存していても、ログインし直さずに使える */
    @Test
    fun renewsExpiredToken() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = """{"token":"token-1","refreshToken":"refresh-1"}""") { request ->
                    when {
                        request.url.encodedPath == "/login/oauth/access_token" -> {
                            respond("""{"access_token": "token-2", "refresh_token": "refresh-2"}""")
                        }

                        request.headers["Authorization"] != "Bearer token-2" -> {
                            respondError(HttpStatusCode.Unauthorized)
                        }

                        else -> {
                            respond("""{"data": {"search": ${found()}}}""")
                        }
                    }
                }
            showApp(AppContainer(platform))

            waitForCondition { platform.tokenStore.credentials?.token == "token-2" }

            waitForOne(hasContentDescription("Profile"))
            onNodeWithText("Copy and open GitHub").assertDoesNotExist()
            assertEquals("refresh-2", platform.tokenStore.credentials?.refreshToken)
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
            showApp(AppContainer(platform))
            waitForOne(hasContentDescription("Settings"))
            onNodeWithContentDescription("Settings").performClick()

            onNodeWithText("Sign out").performScrollTo().performClick()

            waitForOne(hasText("CODE-2"))
        }

    /** 選んだ配色を、端末がアプリの外側に描くものにも伝える */
    @Test
    fun selectsTheme() {
        val platform = FakePlatform(token = "token-1") { respond("{}") }
        runComposeUiTest {
            showApp(AppContainer(platform))
            waitForOne(hasContentDescription("Settings"))
            onNodeWithContentDescription("Settings").performClick()
            onNodeWithText("Light").performClick()

            waitForCondition { platform.themes == listOf(AppTheme.System, AppTheme.Light) }
        }

        // 保存した設定を読むまでの間に既定の配色を伝えると、開くたびに配色が一瞬変わる
        platform.themes.clear()
        runComposeUiTest {
            showApp(AppContainer(platform))
            waitForOne(hasContentDescription("Settings"))

            assertEquals(listOf(AppTheme.Light), platform.themes.toList())
        }
    }

    @Test
    fun signsOut() =
        runComposeUiTest {
            val platform = FakePlatform(token = "token-1") { respond("{}") }
            showApp(AppContainer(platform))
            waitForOne(hasContentDescription("Settings"))
            onNodeWithContentDescription("Settings").performClick()

            onNodeWithText("Sign out").performScrollTo().performClick()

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
            showApp(AppContainer(platform))
            showPulls()
            waitForOne(hasText("差分を読みやすくする"))

            onNodeWithText("差分を読みやすくする").performClick()
            waitForOne(hasText("本文の文章"))
            onNodeWithContentDescription("Share").performClick()

            assertEquals(listOf("https://github.com/toga4/octavo/pull/42"), platform.shared.map { it.url })
        }

    @Test
    fun opensDiffFromPull() =
        runComposeUiTest {
            val platform = platformWithDiff()
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitForOne(hasText("本文の文章"))

            onNode(hasText("Files changed", substring = true) and isSelectable()).performClick()

            waitForOne(hasText("    val hanging = 2"))
            onNodeWithText("Overview").performClick()
            waitForOne(hasText("本文の文章"))
        }

    /** 差分で 1 つのコミットを選び、すべての変更に戻す。タブを替えても、選んだコミットは残る */
    @Test
    fun picksCommitInDiff() =
        runComposeUiTest {
            val container = AppContainer(platformWithDiff())
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitForOne(hasText("本文の文章"))

            onNode(hasText("Files changed", substring = true) and isSelectable()).performClick()
            waitForOne(hasContentDescription("Viewed"))
            onNodeWithText("All changes").performClick()
            waitForOne(hasText("abc1234 の題名"))
            onNodeWithText("abc1234 の題名").performClick()
            waitForOne(hasText("1/1"))
            waitForOne(hasText("    val hanging = 2"))
            onNodeWithContentDescription("Viewed").assertDoesNotExist()

            onNodeWithText("Overview").performClick()
            waitForOne(hasText("本文の文章"))
            onNode(hasText("Files changed", substring = true) and isSelectable()).performClick()
            waitForOne(hasText("1/1"))

            onNodeWithText("abc1234 の題名").performClick()
            waitForOne(hasText("All changes"))
            onNodeWithText("All changes").performClick()
            waitForOne(hasContentDescription("Viewed"))
        }

    /** 見ている PR のコミットの一覧のリンクは、同じ画面の差分のタブで開く。戻ると、見ていたタブに戻る */
    @Test
    fun opensCommitsOfShownPull() =
        runComposeUiTest {
            val container = AppContainer(platformWithDiff())
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitForOne(hasText("本文の文章"))

            container.openLink("https://github.com/toga4/octavo/pull/42/commits")
            waitForOne(hasText("abc1234 の題名"))
            onNodeWithText("abc1234 の題名").performClick()
            waitForOne(hasText("1/1"))

            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("本文の文章"))
        }

    /** コピーしたコメントの行がどう直ったかを、自分の PR の差分の見出しから開く */
    @Test
    fun opensRecheckFromDiff() =
        runComposeUiTest {
            val platform = platformWithDiff()
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42/files")
            waitForOne(hasText("    val hanging = 2"))
            onNodeWithText("    val hanging = 2").performClick()
            onNodeWithContentDescription("Comment").performTextInput("名前で保存して。")
            onNodeWithText("Add").performClick()
            waitForOne(hasText("Comments 1"))
            onNodeWithText("Comments 1").performClick()
            waitForOne(hasText("Copy 2"))
            onNodeWithText("Copy 2").performClick()
            onNodeWithContentDescription("Close").performClick()
            waitForOne(hasText("Recheck"))

            onNodeWithText("Recheck").performClick()
            waitForOne(hasContentDescription("Lines unchanged"))
            onNodeWithContentDescription("Copy again").performClick()

            assertEquals(NOTE_MESSAGE, platform.copied.last())
        }

    @Test
    fun copiesNotes() =
        runComposeUiTest {
            val platform = platformWithDiff()
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42/files")
            waitForOne(hasText("    val hanging = 2"))

            onNodeWithText("    val hanging = 2").performClick()
            onNodeWithContentDescription("Comment").performTextInput("名前で保存して。")
            onNodeWithText("Add").performClick()
            waitForOne(hasText("Comments 1"))
            onNodeWithText("Comments 1").performClick()
            // CI の失敗も、初めから一緒にコピーする
            waitForOne(hasText("Copy 2"))
            onNodeWithText("Copy 2").performClick()
            assertEquals(listOf("$NOTE_MESSAGE\n\n$FAILURE_MESSAGE"), platform.copied)
            waitForOne(hasContentDescription("Copied"))

            onNodeWithContentDescription("Include failed checks").performClick()
            onNodeWithContentDescription("Copied").assertDoesNotExist()
            onNodeWithText("Copy 1").performClick()
            assertEquals(NOTE_MESSAGE, platform.copied.last())
            onNodeWithContentDescription("Close").performClick()
            // コピーしたコメントは数えないが、差分には残す
            waitForOne(hasText("Comments"))
            waitForOne(hasText("名前で保存して。"))
        }

    @Test
    fun opensDiffFromTalk() =
        runComposeUiTest {
            val container = AppContainer(platformWithDiff())
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitForOne(hasText("本文の文章"))

            onNodeWithText("Activity").performClick()
            waitForOne(hasText("定数にしませんか?"))
            onNodeWithText("DiffLine.kt:2").performClick()

            waitForOne(hasText("    val hanging = 2"))
            waitForOne(hasContentDescription("Conversations in the diff"))
            // 差分でも、行の下に同じ会話を見せる
            waitForOne(hasText("定数にしませんか?"))
            onNodeWithText("DiffLine.kt", substring = true).performClick()
            onNodeWithText("    val hanging = 2").assertDoesNotExist()
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("Comments 1"))
            waitForOne(hasText("定数にしませんか?"))

            // 差分を読んだ後にもう一度押しても、畳んだファイルを開いて、その場所へ移る
            onNodeWithText("DiffLine.kt:2").performClick()
            waitForOne(hasText("    val hanging = 2"))
        }

    /** 会話を解決すると、GitHub から読み直して、未解決の数も減らす */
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
                            "timelineItems(" in body -> {
                                timelineResponse()
                            }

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
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitForOne(hasText("Activity") and hasText("1"))
            onNodeWithText("Activity").performClick()
            waitForOne(hasText("Unresolved 1"))
            waitForIdle()

            // 小さい画面では、会話の数と会話が同時に入らない
            val list = onNode(isVerticalList())
            list.performScrollToNode(hasText("定数にしませんか?"))
            onNodeWithText("Resolve").performScrollTo().performClick()
            waitForOne(hasText("Activity") and !hasText("1"))
            list.performScrollToIndex(0)
            waitForOne(hasText("Unresolved 0"))
        }

    @Test
    fun copiesFailedCheck() =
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
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitForOne(hasText("本文の文章"))

            onNodeWithText("Checks").performClick()
            waitForOne(hasText("長すぎる"))
            onNodeWithContentDescription("Include in copy").performClick()
            onNodeWithText("Copy 1").performClick()

            assertEquals(
                listOf(FAILURE_MESSAGE),
                platform.copied,
            )
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("本文の文章"))
        }

    @Test
    fun copiesFailedCheckWithNotes() =
        runComposeUiTest {
            val platform = platformWithDiff()
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42/files")
            waitForOne(hasText("    val hanging = 2"))
            onNodeWithText("    val hanging = 2").performClick()
            onNodeWithContentDescription("Comment").performTextInput("名前で保存して。")
            onNodeWithText("Add").performClick()
            waitForOne(hasText("Comments 1"))

            container.openLink("https://github.com/toga4/octavo/pull/42/checks")
            waitForOne(hasText("長すぎる"))
            onNodeWithContentDescription("Include in copy").performClick()
            onNodeWithText("Copy 2").performClick()

            assertEquals(listOf("$NOTE_MESSAGE\n\n$FAILURE_MESSAGE"), platform.copied)
        }

    @Test
    fun opensDiffFromChecks() =
        runComposeUiTest {
            val container = AppContainer(platformWithDiff())
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42/checks")
            waitForOne(hasText("長すぎる"))

            // 原因の行 (26) は、差分に出ている行の外にある。ファイルを開く
            onNodeWithText("DiffLine.kt:26").performClick()

            waitForOne(hasText("    val hanging = 2"))
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("長すぎる"))
        }

    /** マージできない理由から会話へ移り、鍵を開けてマージする */
    @Test
    fun mergesPull() =
        runComposeUiTest {
            var isMerged = false
            val merges = Records<String>()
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
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42")
            waitForOne(hasContentDescription("Merge"))

            onNodeWithContentDescription("Merge").performClick()
            waitForOne(hasText("Unresolved conversations: 1"))
            onNodeWithText("Unresolved conversations: 1").performClick()
            waitForOne(hasText("Unresolved 0") and isOn())
            onNodeWithText("Overview").performClick()
            onNodeWithContentDescription("Bypass rules").performClick()
            onNodeWithContentDescription("Merge").performClick()
            waitForOne(hasText("into main"))
            onNodeWithText("into main").performClick()

            waitForOne(hasText("Merged"))
            assertEquals(listOf("""{"sha":"head","merge_method":"merge","bypass_rules":true}"""), merges.all)
        }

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
                "timelineItems(" in body -> respond(timelineResponse())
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
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/42/checks")
            waitForOne(hasText("長すぎる"))

            onNodeWithText("lint").performClick()
            waitForOne(hasText("Error: 行が長すぎる"))
            onNodeWithContentDescription("More").performClick()
            onNodeWithText("View run").performClick()

            waitForOne(hasText("長い行の見せ方を選べるようにする"))
            // 実行の画面から同じジョブを開き、また実行の画面へ移ると、重ねずに戻る
            onNodeWithText("lint").performClick()
            waitForOne(hasText("Error: 行が長すぎる"))
            onNodeWithContentDescription("More").performClick()
            onNodeWithText("View run").performClick()
            waitForOne(hasText("長い行の見せ方を選べるようにする"))
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("Error: 行が長すぎる"))
        }

    @Test
    fun opensLinkAfterSigningIn() =
        runComposeUiTest {
            val platform = FakePlatform { respond(PULL) }
            val container = AppContainer(platform)
            showApp(container)

            container.openLink("https://github.com/toga4/octavo/pull/42")
            container.session.signIn(Credentials("token-1"))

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
                            "timelineItems(" in body -> issueTimelineResponse()
                            "planningStatuses" in body -> statusResponse()
                            """"number":7""" in body -> issueResponse(title = "Parent issue")
                            else -> issueResponse()
                        },
                    )
                }
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/issues/12#issuecomment-1")
            waitForOne(hasText("In progress"))

            onNodeWithText("#42").performClick()
            waitForOne(hasText("差分を読みやすくする"))
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("In progress"))
            onNodeWithText("#7").performClick()
            waitForOne(hasText("Parent issue"))
            onNodeWithContentDescription("Share").performClick()

            assertEquals(listOf("https://github.com/toga4/octavo/issues/7"), platform.shared.map { it.url })
            assertEquals(listOf("Parent issue #7"), platform.shared.map { it.title })
        }

    /** 出来事を指すリンクから開くと、その番号の出来事を引いて見せる */
    @Test
    fun opensLinkedEvent() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    respond(
                        when {
                            request.url.encodedPath.endsWith("/issues/events/9") -> """{"node_id": "locked"}"""
                            "timelineItems(" in body -> issueTimelineResponse(happenedNode("LockedEvent", "locked"))
                            "planningStatuses" in body -> statusResponse()
                            else -> issueResponse(bodyHtml = "<p>長い文</p>".repeat(100))
                        },
                    )
                }
            val container = AppContainer(platform)
            showApp(container)

            container.openLink("https://github.com/toga4/octavo/issues/12?email_source=notifications#event-9")

            waitForOne(hasText(ActivityKind.Locked.text))
            onNodeWithText(ActivityKind.Locked.text).assertIsDisplayed()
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
            showApp(AppContainer(platform))
            showPulls()
            waitForOne(hasText("差分を読みやすくする"))
            onNodeWithContentDescription("Issues").performClick()

            onNodeWithContentDescription("New issue").performClick()
            onNodeWithContentDescription("Pull requests").assertDoesNotExist()
            onNodeWithText("Find a repository").performClick()
            waitForOne(hasText("toga4/octavo"))
            onNodeWithText("toga4/octavo").performClick()
            waitForOne(hasText("不具合"))
            onNodeWithContentDescription("Title").performTextInput("色が遅れる")
            onNodeWithContentDescription("Create issue").performClick()
            waitForOne(hasText("In progress"))
            waitForOne(hasText("色が遅れる"))

            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasContentDescription("Pull requests"))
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
            showApp(AppContainer(platform))
            showPulls()
            waitForOne(hasText("差分を読みやすくする"))
            onNodeWithText("Review requests", substring = true).performClick()

            onNodeWithContentDescription("Issues").performClick()
            waitForOne(hasContentDescription("In review"))
            onNodeWithText("一覧を足す").performClick()
            waitForOne(hasText("In progress"))
            // 下のタブは、一覧だけに出す
            onNodeWithContentDescription("Pull requests").assertDoesNotExist()
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasContentDescription("In review"))
            onNodeWithContentDescription("Pull requests").performClick()

            waitForOne(hasText("Review requests", substring = true) and isSelected())
        }

    /** PR と Issue の一覧と、Issue の画面の応答 */
    private fun homeResponse(
        body: String,
        issueTitle: String = "一覧を足す",
    ): String {
        val asksStatus = "planningStatuses" in body
        return when {
            "timelineItems(" in body -> issueTimelineResponse()
            "issue(number" in body -> if (asksStatus) statusResponse() else issueResponse(issueTitle)
            "is:issue" in body -> issuesResponse()
            asksStatus -> issueStatusesResponse()
            else -> PULLS
        }
    }

    /** 未読の印は、ほかの一覧を見ている間も付く。通知を押すと、その PR を開いて既読にする */
    @Test
    fun opensNotification() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    respond(
                        when {
                            request.url.encodedPath == "/notifications" -> "[${threadNode("42")}]"
                            "repository0" in body -> """{"data": {"repository0": null}}"""
                            "pullRequest(number" in body -> pullResponse()
                            else -> homeResponse(body)
                        },
                    )
                }
            showApp(AppContainer(platform))
            waitForOne(hasContentDescription("Has unread items"))

            onNodeWithContentDescription("Notifications").performClick()
            waitForOne(hasText("PullRequest 42"))
            onNodeWithText("PullRequest 42").performClick()
            waitForOne(hasContentDescription("Back"))
            onNodeWithContentDescription("Back").performClick()

            waitForOne(hasText("PullRequest 42"))
            onNodeWithContentDescription("Unread").assertDoesNotExist()
        }

    @Test
    fun opensUnsupportedLinkInBrowser() =
        runComposeUiTest {
            val platform = FakePlatform(token = "token-1") { respond("{}") }
            val container = AppContainer(platform)
            showApp(container)

            container.openLink("https://github.com/toga4/octavo/wiki")

            waitForCondition { platform.opened == listOf("https://github.com/toga4/octavo/wiki") }
        }

    protected companion object {
        const val PULLS = """
            {"data": {"search": {"total": 1, "pageInfo": {"hasNextPage": false}, "nodes": [{
              "id": "a", "number": 42, "title": "差分を読みやすくする", "state": "OPEN", "isDraft": true,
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
            "isMinimized": false, "viewerCanUpdate": false, "viewerCanDelete": false, "viewerDidAuthor": true, "viewerCanReact": true, "diffHunk": "@@ -1,1 +1,2 @@\n fun a() {\n+    val hanging = 2"
          }]}
        }"""
        const val ENTRIES = """
            {"data": {"repository": {"pullRequest": {
              "id": "a", "title": "差分を読みやすくする", "headRefOid": "head", "baseRefOid": "base", "baseRefName": "main", "viewerDidAuthor": true,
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
            """{"sha": "abc1234", "node_id": "commit-1", "commit": {"message": "Title"}, "parents": [], "files": $PATCHES}"""
        val PULL = pullResponse(isDraft = true)
    }
}
