package dev.clomie.octavo

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.timeline.timelineResponse
import dev.clomie.octavo.feature.pull.pullResponse
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlin.test.Test

/** push したブランチから PR を作る、アプリ全体のテスト。JVM と、Robolectric の Android の両方で動かす */
@OptIn(ExperimentalTestApi::class)
abstract class NewPullAppTest {
    private val platform =
        FakePlatform(token = "token-1") { request ->
            val path = request.url.encodedPath
            val body = request.body.toByteArray().decodeToString()
            respond(
                when {
                    "/compare/" in path -> CHANGES
                    "createPullRequest" in body -> """{"data": {"result": {"pullRequest": {"number": 42}}}}"""
                    "pullRequestTemplates" in body -> TARGET
                    "compare(headRef" in body -> COMPARISON
                    "before: ref(" in body -> BRANCHES
                    "isGenerated" in body -> """{"data": {"repository": {"object": {"f0": {"isGenerated": false}}}}}"""
                    "timelineItems(" in body -> timelineResponse()
                    "list: " in body -> TALKS
                    "mergeStateStatus" in body || "lastCommit" in body -> pullResponse()
                    else -> """{"data": {"search": ${found()}}}"""
                },
            )
        }

    /** `git push` が表示した URL から PR を作る。書く欄を畳むと変更を読め、作り終えた画面から戻っても、書く欄は出ない */
    @Test
    fun createsFromPushedBranch() =
        runComposeUiTest {
            val container = AppContainer(platform)
            showApp(container)
            container.openLink("https://github.com/toga4/octavo/pull/new/fix-line")
            waitForOne(hasText("行番号をそろえる"))

            onNodeWithContentDescription("Collapse editor").performClick()
            waitForOne(hasContentDescription("Find in diff"))
            onNodeWithContentDescription("Expand editor").performClick()
            waitForOne(hasContentDescription("Collapse editor"))
            onNodeWithContentDescription("Create pull request").performClick()

            waitForOne(hasText("差分を読みやすくする"))
            onNodeWithContentDescription("Back").performClick()
            waitForOne(hasContentDescription("Repositories"))
        }

    private companion object {
        const val COMMIT = """{"sha": "0123abc", "commit": {"message": "行番号をそろえる"}}"""
        const val CHANGES =
            """{"merge_base_commit": $COMMIT, "total_commits": 1, "commits": [$COMMIT], "files": [
              {"filename": "Line.kt", "status": "modified", "additions": 1, "deletions": 0,
              "patch": "@@ -1,2 +1,3 @@\n fun draw() {\n+    val hanging = 2\n }"}]}"""
        const val TARGET =
            """{"data": {"repository": {
              "id": "repository", "defaultBranchRef": {"name": "main"}, "pullRequestTemplates": []
            }}}"""
        val COMPARISON =
            """{"data": {"repository": {
              "ref": {"compare": {"aheadBy": 1, "commits": {"nodes": [{"message": "行番号をそろえる"}]}}},
              "pullRequests": ${nodes()}
            }}}"""
        const val BRANCHES = """{"data": {"repository": {"before": {"id": "a"}, "after": {"id": "b"}}}}"""
        val TALKS = """{"data": {"repository": {"pullRequest": {"headRefOid": "head", "list": ${nodes()}}}}}"""
    }
}
