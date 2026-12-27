package dev.clomie.octavo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.actions.jobResponse
import dev.clomie.octavo.core.actions.jobsResponse
import dev.clomie.octavo.core.actions.runResponse
import dev.clomie.octavo.core.checks.commitChecksResponse
import dev.clomie.octavo.core.checks.job
import dev.clomie.octavo.core.release.ASSETS
import dev.clomie.octavo.core.release.releaseNode
import dev.clomie.octavo.core.release.releaseResponse
import dev.clomie.octavo.core.release.releasesResponse
import dev.clomie.octavo.core.timeline.issueTimelineResponse
import dev.clomie.octavo.feature.diff.commitFilesResponse
import dev.clomie.octavo.feature.diff.commitResponse
import dev.clomie.octavo.feature.file.BlameSample
import dev.clomie.octavo.feature.file.blameResponse
import dev.clomie.octavo.feature.file.blamedCommitNode
import dev.clomie.octavo.feature.file.usageFilesResponse
import dev.clomie.octavo.feature.file.usageSearchResponse
import dev.clomie.octavo.feature.history.historyNode
import dev.clomie.octavo.feature.history.historyResponse
import dev.clomie.octavo.feature.issue.issueResponse
import dev.clomie.octavo.feature.issue.statusResponse
import dev.clomie.octavo.feature.issues.issueStatusesResponse
import dev.clomie.octavo.feature.issues.issuesResponse
import dev.clomie.octavo.feature.issues.newIssueResponse
import dev.clomie.octavo.feature.overview.CONTRIBUTORS_RESPONSE
import dev.clomie.octavo.feature.overview.LICENSE_RESPONSE
import dev.clomie.octavo.feature.overview.README_RESPONSE
import dev.clomie.octavo.feature.overview.overviewDetailsResponse
import dev.clomie.octavo.feature.overview.overviewResponse
import dev.clomie.octavo.feature.repositories.repositoriesResponse
import dev.clomie.octavo.feature.repositories.repositoryNode
import dev.clomie.octavo.feature.repositories.statusNode
import dev.clomie.octavo.feature.repositories.statusesResponse
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** リポジトリの画面から始まる、アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class RepositoryAppTest {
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
                                """{"data": {"search": ${found()}}}"""
                            }
                        },
                    )
                }
            val container = AppContainer(platform)
            showApp(container)
            waitForOne(hasContentDescription("Repositories"))

            onNodeWithContentDescription("Repositories").performClick()
            waitForOne(hasText("v0.1.202"))
            onNodeWithText("toga4/octavo").performClick()
            waitForOne(hasContentDescription("Pin to top"))
            onNodeWithContentDescription("Pin to top").performClick()
            onNodeWithText("Actions").performClick()
            waitForOne(hasText("長い行の見せ方を選べるようにする"))
            onNodeWithText("長い行の見せ方を選べるようにする").performClick()
            waitForOne(hasText("lint"))
            repeat(2) { onNodeWithContentDescription("Back").performClick() }

            waitForOne(hasContentDescription("Pinned"))
        }

    /** リポジトリのリンクから概要を開き、GitHub の star を付けて、最新の Release とコミットの履歴へ移る */
    @Test
    fun opensPagesFromOverview() =
        runComposeUiTest {
            var isStarred = false
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    if ("addStar" in body) isStarred = true
                    respond(answerOverview(request.url.encodedPath, body, isStarred))
                }
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo")
            waitForOne(hasText("Star 12"))

            onNodeWithText("Star 12").performClick()
            waitForOne(hasText("Star 13") and isOn())
            waitForOne(hasText("v0.1.202"))
            onNodeWithText("v0.1.202").performClick()
            waitForOne(hasText("Files"))
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("概要のタブを足す"))
            onNodeWithText("概要のタブを足す").performClick()
            waitForOne(hasText("木を開けるようにする"))
            onNodeWithContentDescription("Back").performClick()

            waitForOne(hasText("Star 13"))
            onNodeWithContentDescription("Share").performClick()
            assertEquals(listOf("https://github.com/toga4/octavo"), platform.shared.map { it.url })
        }

    private fun answerOverview(
        path: String,
        body: String,
        isStarred: Boolean,
    ): String =
        when {
            path.endsWith("/readme") -> README_RESPONSE
            path.endsWith("/contributors") -> CONTRIBUTORS_RESPONSE
            path.endsWith("/license") -> LICENSE_RESPONSE
            path.endsWith("/assets") -> ASSETS
            "addStar" in body -> """{"data": {"addStar": {"clientMutationId": null}}}"""
            "stargazerCount" in body -> overviewResponse(stars = if (isStarred) 13 else 12, isStarred = isStarred)
            "counted:" in body -> overviewDetailsResponse()
            "descriptionHTML" in body -> releaseResponse()
            "history(" in body -> historyResponse(historyNode("abc1234", "木を開けるようにする"))
            else -> REPOSITORY
        }

    /** コードのタブで木を開き、フォルダーの中のファイルを開いて、行の URL をコピーする */
    @Test
    fun opensFileInTree() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    respond(
                        when {
                            "on Blob" in body -> {
                                code("""{"byteSize": 9, "isTruncated": false, "text": "a()\nb()"}""")
                            }

                            "folder0" in body -> {
                                FOLDER
                            }

                            "on Tree" in body -> {
                                code(ROOT_FOLDER)
                            }

                            else -> {
                                REPOSITORY
                            }
                        },
                    )
                }
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo")

            waitForOne(hasText("Code"))
            onNodeWithText("Code").performClick()
            waitForOne(hasText("src"))
            onNodeWithText("src").performClick()
            waitForOne(hasText("App.kt"))
            onNodeWithText("App.kt").performClick()
            waitForOne(hasText("b()"))
            onNodeWithText("b()").performClick()
            waitForOne(hasText("App.kt:2"))
            onNodeWithContentDescription("Copy permalink").performClick()

            assertEquals(listOf("https://github.com/toga4/octavo/blob/c0ffee/src/App.kt#L2"), platform.copied)
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("App.kt"))
        }

    /** blame のリンクから開き、前の時点に移って戻る */
    @Test
    fun opensFileBeforeChange() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    respond(
                        when {
                            "blame(" in body && "abc12340" in body -> blameResponse(BlameSample(1, 1, "def5678"))
                            "blame(" in body -> blameResponse(BlameSample(1, 1, "abc1234"))
                            "messageHeadline" in body && "C_def5678" in body -> commits("def5678")
                            "messageHeadline" in body -> commits("abc1234")
                            "on Blob" in body && "abc12340" in body -> code(FILE).replace("c0ffee", "abc12340")
                            "on Blob" in body -> code(FILE)
                            else -> REPOSITORY
                        },
                    )
                }
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/blame/main/src/App.kt")

            waitForOne(hasText("abc1234 の題名"))
            onNodeWithContentDescription("View blame prior to this change").performClick()
            waitForOne(hasText("def5678 の題名"))
            onNodeWithContentDescription("Back").performClick()

            waitForOne(hasText("abc1234 の題名"))
        }

    /** 名前を押して見つけた定義へ移り、戻ると、一覧を開いたままの元の画面に戻る */
    @Test
    fun opensDefinitionInOtherFile() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    respond(
                        when {
                            request.url.encodedPath == "/search/code" -> usageSearchResponse("src/App.kt", "src/Row.kt")
                            "file0" in body -> usageFilesResponse(""""// 幅\nfun width() = 1"""")
                            "src/Row.kt" in body -> code(FILE.replace("a()", "// 幅\\nfun width() = 1"))
                            "on Blob" in body -> code(FILE.replace("a()", "width()"))
                            else -> REPOSITORY
                        },
                    )
                }
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/blob/main/src/App.kt")

            waitForOne(hasText("width()"))
            onNodeWithText("width()", useUnmergedTree = true).performTouchInput { click(Offset(2f, center.y)) }
            waitForOne(hasText("fun width() = 1"))
            onNodeWithText("fun width() = 1").performClick()
            waitForOne(hasText("Row.kt", substring = true) and hasText("src/", substring = true).not())
            onNodeWithContentDescription("Close").assertDoesNotExist()
            onNodeWithContentDescription("Back").performClick()

            waitForOne(hasContentDescription("Close"))
        }

    /** 開いたフォルダーの履歴から、コミットの時点のフォルダーを開く */
    @Test
    fun opensHistoryOfFolder() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    respond(
                        when {
                            "history(" in body -> historyResponse(historyNode("abc1234", "木を開けるようにする"))
                            "on Blob" in body -> code("{}")
                            "folder0" in body -> FOLDER
                            "on Tree" in body -> code(ROOT_FOLDER)
                            else -> REPOSITORY
                        },
                    )
                }
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/tree/HEAD")
            waitForOne(hasText("src"))
            onNodeWithText("src").performClick()
            waitForOne(hasContentDescription("History of src"))
            onNodeWithContentDescription("History of src").performClick()
            waitForOne(hasText("木を開けるようにする"))
            onNodeWithContentDescription("Share").performClick()
            assertEquals(listOf("https://github.com/toga4/octavo/commits/main/src"), platform.shared.map { it.url })

            onNodeWithContentDescription("Browse files at this commit").performClick()

            waitForOne(hasText("abc1234"))
        }

    /** 設定から、今の版の変更点を開く */
    @Test
    fun opensReleaseOfVersion() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    respond(
                        when {
                            request.url.encodedPath.endsWith("/assets") -> ASSETS
                            "descriptionHTML" in body && "v0.1.202" in body -> releaseResponse()
                            else -> "{}"
                        },
                    )
                }
            showApp(AppContainer(platform))
            waitForOne(hasContentDescription("Settings"))
            onNodeWithContentDescription("Settings").performClick()

            onNodeWithText("Version").performScrollTo().performClick()

            waitForOne(hasText("Files"))
            onNodeWithContentDescription("Share").performClick()
            assertEquals(
                listOf("https://github.com/toga4/octavo/releases/tag/v0.1.202"),
                platform.shared.map { it.url },
            )
        }

    /** リンクからコミットを開き、親のコミットへ移って戻る */
    @Test
    fun opensCommitLink() =
        runComposeUiTest {
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val path = request.url.encodedPath
                    val body = request.body.toByteArray().decodeToString()
                    respond(
                        when {
                            path.endsWith("/commits/0123456789") -> commitFilesResponse("0123456789", "前の変更")
                            path.endsWith("/commits/abc1234") -> commitFilesResponse("abc1234", "行の色を切り出す")
                            "messageBodyHTML" in body -> commitResponse(message = "色を決める所を分ける。")
                            else -> """{"data": {"repository": {"object": null}}}"""
                        },
                    )
                }
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/commit/abc1234")
            waitForOne(hasText("色を決める所を分ける。"))

            onNodeWithText("前の変更").performScrollTo().performClick()
            waitForOne(hasText("0123456"))
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("行の色を切り出す"))
            onNodeWithContentDescription("Share").performClick()

            assertEquals(listOf("https://github.com/toga4/octavo/commit/abc1234"), platform.shared.map { it.url })
        }

    /** コミットの Checks の行から、失敗の原因を見て、差分のその行へ移る */
    @Test
    fun opensChecksOfCommit() =
        runComposeUiTest {
            val patch = """@@ -25,2 +25,3 @@\n val a = 1\n+val hanging = 2\n val b = 3"""
            val file =
                """{"filename": "ui/DiffLine.kt", "status": "modified", "additions": 1, "deletions": 0, "patch": "$patch"}"""
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val path = request.url.encodedPath
                    val body = request.body.toByteArray().decodeToString()
                    respond(
                        when {
                            path.endsWith("/commits/abc1234") -> {
                                commitFilesResponse("abc1234", "行の色を切り出す", file)
                            }

                            path.endsWith("/annotations") -> {
                                """[{"path": "ui/DiffLine.kt", "start_line": 26, "annotation_level": "failure",
                                    "message": "長すぎる"}]"""
                            }

                            "messageBodyHTML" in body -> {
                                commitResponse(message = "色を決める所を分ける。")
                            }

                            "oid id statusCheckRollup" in body -> {
                                commitChecksResponse(job("lint", "FAILURE", jobId = 11))
                            }

                            else -> {
                                """{"data": {"repository": {"object": null}}}"""
                            }
                        },
                    )
                }
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/commit/abc1234")
            waitForOne(hasText("色を決める所を分ける。"))

            onNodeWithText("lint").performScrollTo().performClick()
            waitForOne(hasText("長すぎる"))
            onNodeWithText("DiffLine.kt:26").performClick()

            waitForOne(hasText("val hanging = 2"))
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
            showApp(container)

            container.openLink("https://github.com/toga4/octavo/actions")

            waitForOne(hasText("長い行の見せ方を選べるようにする"))
            onNodeWithContentDescription("Share").performClick()
            assertEquals(listOf("https://github.com/toga4/octavo/actions"), platform.shared.map { it.url })
        }

    /** Issue の一覧のリンクから、そのリポジトリに新しい Issue を作り、できた Issue の画面を開く */
    @Test
    fun createsIssueInRepository() =
        runComposeUiTest {
            val created = Records<String>()
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    if ("createIssue" in body) created += body
                    respond(
                        when {
                            "createIssue" in body || "issueTemplates" in body -> newIssueResponse(body)
                            "timelineItems(" in body -> issueTimelineResponse()
                            "issue(number" in body && "planningStatuses" in body -> statusResponse()
                            "issue(number" in body -> issueResponse("色が遅れる")
                            "search(" in body -> issuesResponse()
                            "planningStatuses" in body -> issueStatusesResponse()
                            else -> REPOSITORY
                        },
                    )
                }
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/issues")
            waitForOne(hasText("一覧を足す"))

            onNodeWithContentDescription("New issue").performClick()
            waitForOne(hasText("New issue"))
            // 前に選んだリポジトリを選び直さなくても、開いているリポジトリの雛形から始まる
            waitForOne(hasText("要望"))
            onNodeWithContentDescription("Title").performTextInput("色が遅れる")
            onNodeWithContentDescription("Create issue").performClick()

            waitForOne(hasText("色が遅れる"))
            waitForOne(hasText("In progress"))
            assertContains(created.all.single(), "id-of-octavo")
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasText("一覧を足す"))
        }

    /** PR の一覧を言葉で探し、開いて戻っても、探した言葉を残す */
    @Test
    fun keepsWordsAfterOpeningPull() =
        runComposeUiTest {
            val queries = Records<String>()
            val platform =
                FakePlatform(token = "token-1") { request ->
                    val body = request.body.toByteArray().decodeToString()
                    if ("search(" in body) queries += body
                    respond(if ("search(" in body) PULLS else REPOSITORY)
                }
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pulls")
            waitForOne(hasText("差分を読みやすくする"))

            onNodeWithContentDescription("Filter by words").performClick()
            onNodeWithContentDescription("Search titles and descriptions").performTextInput("行番号 aut")
            onNodeWithText("author:").performClick()
            onNodeWithText("@me").performClick()
            waitForCondition { queries.all.any { "is:open (行番号 author:@me) sort:" in it } }
            waitForOne(hasText("差分を読みやすくする"))
            onNodeWithText("差分を読みやすくする").performClick()
            waitForOne(hasContentDescription("Back"))
            onNodeWithContentDescription("Back").performClick()

            waitForOne(hasText("行番号 author:@me", substring = true))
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
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/releases")
            waitForOne(hasText("v0.1.200"))
            waitForOne(hasText("octavo.apk"))

            onNodeWithText("v0.1.200").performClick()
            waitForOne(hasText("Files"))
            onNodeWithText("octavo.apk").performClick()

            waitForOne(hasContentDescription("Downloaded"))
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
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/actions")
            waitForOne(hasContentDescription("Run workflow"))

            onNodeWithContentDescription("Run workflow").performClick()
            waitForOne(hasText("Run on main"))
            onNodeWithText("main").performClick()
            waitForOne(hasText("wide"))
            onNodeWithText("wide").performClick()
            waitForOne(hasText("Run on wide"))
            onNodeWithText("Run on wide").assertIsNotEnabled()
            onNodeWithContentDescription("変更の説明").performTextInput("直した")
            waitForOne(hasText("Run on wide").and(isEnabled()))
            onNodeWithText("Run on wide").performClick()

            waitForOne(hasText("lint"))
            onNodeWithText("Run on wide").assertDoesNotExist()
        }

    private companion object {
        val PULLS =
            """{"data": {"search": ${found(
                """{
                  "id": "a", "number": 42, "title": "差分を読みやすくする", "state": "OPEN", "isDraft": true,
                  "updatedAt": "2026-01-02T03:04:05Z",
                  "repository": {"name": "octavo", "owner": {"__typename": "User", "login": "toga4"}},
                  "reviewThreads": ${nodes()}
                }""",
            )}}}"""
        const val REPOSITORY =
            """{"data": {"repository": {"id": "R_1", "name": "octavo",
              "owner": {"__typename": "User", "login": "toga4", "avatarUrl": null},
              "viewerPermission": "ADMIN"}}}"""
        const val FOLDER =
            """{"data": {"repository": {"folder0": {"entries": [
              {"name": "App.kt", "type": "blob", "mode": 33188}, {"name": "a.md", "type": "blob", "mode": 33188}]}}}}"""

        const val FILE = """{"byteSize": 3, "isTruncated": false, "text": "a()"}"""

        fun commits(commit: String) = """{"data": {"nodes": [${blamedCommitNode(commit)}]}}"""

        const val ROOT_FOLDER = """{"entries": [{"name": "src", "type": "tree", "mode": 16384}]}"""

        /** ファイルかフォルダーを、既定のブランチで見つけた応答 */
        fun code(content: String) =
            """{"data": {"repository": {"defaultBranchRef": {"name": "main"},
              "content0": $content, "commit0": {"oid": "c0ffee"}}}}"""

        val BRANCHES = """{"data": {"repository": {"refs": ${nodes("""{"name": "wide"}""")}}}}"""
        const val WORKFLOWS =
            """{"workflows": [{"id": 1, "name": "Release", "path": ".github/workflows/release.yaml",
              "state": "active"}]}"""
        const val WORKFLOW_FILES =
            """{"data": {"repository": {"defaultBranchRef": {"name": "main"}, "object": {"entries": [
              {"name": "release.yaml", "object": {"text":
              "name: Release\non: {workflow_dispatch: {inputs: {note: {description: 変更の説明, required: true}}}}"}}
              ]}}}}"""
    }
}
