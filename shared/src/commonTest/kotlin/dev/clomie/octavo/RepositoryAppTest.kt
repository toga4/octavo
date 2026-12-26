package dev.clomie.octavo

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.actions.jobResponse
import dev.clomie.octavo.core.actions.jobsResponse
import dev.clomie.octavo.core.actions.runResponse
import dev.clomie.octavo.core.release.ASSETS
import dev.clomie.octavo.core.release.releaseNode
import dev.clomie.octavo.core.release.releaseResponse
import dev.clomie.octavo.core.release.releasesResponse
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

    private companion object {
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
    }
}
