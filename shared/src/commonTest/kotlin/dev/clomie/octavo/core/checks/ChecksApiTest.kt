package dev.clomie.octavo.core.checks

import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.HeldRun
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import dev.clomie.octavo.redirectToBlob
import dev.clomie.octavo.serveFile
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class ChecksApiTest {
    /** 失敗したジョブへの GitHub の応答。テストごとに決める */
    private var annotations = "[]"
    private var log: LogReply = LogReply.Missing(HttpStatusCode.Gone)
    private var checkRunOutput = """{"output": {"title": null, "summary": null}}"""
    private val changed = listOf("shared/src/A.kt", "ui/diff/DiffLine.kt")
    private var changedCalls = 0
    private val queries = mutableListOf<String>()

    @Test
    fun separatesResultsAndKeepsLatestOfEachCheck() =
        runTest {
            val api =
                api(
                    checksResponse(
                        job("lint", "FAILURE", isRequired = true),
                        job("test", "FAILURE"),
                        job("test", "SUCCESS", startedAt = "2026-01-01T01:00:00Z"),
                        job("build", conclusion = null, completedAt = null),
                        job("release", "SKIPPED"),
                        job("preview", "CANCELLED"),
                        job("format", "SUCCESS"),
                        job("test", "FAILURE", workflow = "Nightly"),
                        appCheck("scan"),
                        statusContext("deploy", state = "PENDING"),
                    ),
                )

            val checks = api.load(PullSubject).checks

            assertEquals("7be20d1", checks.sha)
            assertEquals(
                // マージに必須のものが先で、あとは名前の順
                listOf(Triple("CI", "lint", true), Triple(null, "scan", false), Triple("Nightly", "test", false)),
                checks.failed.map { Triple(it.workflow, it.name, it.isRequired) },
            )
            assertEquals(listOf("build", "deploy"), checks.running.map { it.name })
            assertEquals(listOf("format", "test"), checks.passed.map { it.name })
            assertEquals(listOf("release"), checks.skipped.map { it.name })
            assertEquals(listOf("preview"), checks.cancelled.map { it.name })
            assertEquals(listOf("test" to CheckNode.Result.Failed), checks.superseded.map { it.name to it.result })
        }

    @Test
    fun readsResponseOfGitHubForRealPull() =
        runTest {
            // toga4/octavo の #18 の問い合わせに、GitHub が実際に返した応答
            val checks =
                api(REAL_CHECKS_RESPONSE).load(ChecksSubject.Pull(PullRequestRef("toga4", "octavo", 18))).checks

            assertEquals("098c8cc2e8289eea91af783820a165817af8b3b8", checks.sha)
            assertEquals(listOf("apk", "build", "smoke"), checks.passed.map { it.name })
            assertEquals(listOf("release"), checks.skipped.map { it.name })
            assertEquals(
                CheckSource.ActionsJob(jobId = 159687836297, runId = 51660365766),
                checks.passed.single { it.name == "build" }.source,
            )
            assertEquals(643.seconds, checks.passed.single { it.name == "build" }.duration)
            assertEquals(
                "https://github.com/toga4/octavo/actions/runs/51660365766/job/159687836297",
                checks.passed.single { it.name == "build" }.url,
            )
        }

    /** 承認を待っている実行は、ジョブをまだ作っていないため、チェックとは別に読む */
    @Test
    fun readsHeldRuns() =
        runTest {
            val suites =
                nodes(
                    suite("CI", 100, "ACTION_REQUIRED"),
                    suite("Docs", 200, "SUCCESS"),
                    suite("Preview", 300, conclusion = null),
                    suite("Release", 400, "ACTION_REQUIRED"),
                )

            suspend fun held(
                isFromFork: Boolean = true,
                isClosed: Boolean = false,
                permission: String = "WRITE",
            ) = api(
                checksResponse(
                    suites = suites,
                    isFromFork = isFromFork,
                    isClosed = isClosed,
                    permission = permission,
                ),
            ).load(PullSubject).held

            assertEquals(HeldRuns(listOf(HeldRun(100, "CI"), HeldRun(400, "Release")), canApprove = true), held())
            assertEquals(
                listOf(false, false, false),
                listOf(held(isFromFork = false), held(isClosed = true), held(permission = "READ"))
                    .map { it.canApprove },
            )
        }

    @Test
    fun tellsWhoMadePull() =
        runTest {
            assertEquals(true, api(checksResponse()).load(PullSubject).isMine)
            assertEquals(false, api(checksResponse(isMine = false)).load(PullSubject).isMine)
        }

    @Test
    fun readsWhereEveryCheckRan() =
        runTest {
            val checks =
                api(
                    checksResponse(
                        job("lint", "FAILURE", jobId = 11, runId = 22),
                        appCheck("scan", checkRunId = 33),
                        statusContext("deploy"),
                    ),
                ).load(PullSubject).checks

            assertEquals(
                mapOf(
                    "lint" to CheckSource.ActionsJob(11, 22),
                    "scan" to CheckSource.CheckRun(33),
                    "deploy" to CheckSource.Status,
                ),
                checks.failed.associate { it.name to it.source },
            )
            assertEquals(
                listOf("https://github.com/toga4/octavo/actions/runs/22/job/11"),
                checks.failed.filter { it.name == "lint" }.map { it.url },
            )
        }

    @Test
    fun readsEveryPageOfChecksWithSameFields() =
        runTest {
            val first = (1..100).map { job("pass-$it") }.toTypedArray()
            val api =
                api(
                    checksResponse(*first, next = "cursor-1"),
                    next = nextChecksResponse(job("failing", "FAILURE", jobId = 12345, runId = 678)),
                )

            val checks = api.load(PullSubject).checks

            assertEquals(100, checks.passed.size)
            // 2 ページ目も、再実行とログの読み込みに要る番号を問い合わせる
            assertTrue(queries.all { "databaseId" in it && "completedAt" in it }, "$queries")
            assertEquals(2, queries.size)
            assertEquals(CheckSource.ActionsJob(12345, 678), checks.failed.single().source)
        }

    @Test
    fun countsLikeSummaryOfPull() =
        runTest {
            val nodes =
                arrayOf(
                    job("a", "FAILURE"),
                    job("a", "SUCCESS", startedAt = "2026-01-01T01:00:00Z"),
                    job("b", "FAILURE"),
                    job("c", conclusion = null, completedAt = null),
                    job("d"),
                )

            val checks = api(checksResponse(*nodes)).load(PullSubject).checks

            assertEquals(listOf(1, 1, 2), listOf(checks.failed.size, checks.running.size, checks.passed.size))
        }

    @Test
    fun readsDurationOfCheckSkippedBeforeItStarted() =
        runTest {
            val checks =
                api(
                    checksResponse(
                        job(
                            "release",
                            "SKIPPED",
                            startedAt = "2026-01-01T00:00:10Z",
                            completedAt = "2026-01-01T00:00:00Z",
                        ),
                    ),
                ).load(PullSubject).checks

            assertEquals(0.seconds, checks.skipped.single().duration)
        }

    @Test
    fun usesDurationsOfBaseBranchForPassedChecksOnly() =
        runTest {
            val base =
                nodes(
                    job("test", "SUCCESS", completedAt = "2026-01-01T00:02:00Z"),
                    job("lint", "FAILURE"),
                    job("build", conclusion = null, completedAt = null),
                )
            val api =
                api(
                    checksResponse(),
                    base = baseResponse(base),
                )

            assertEquals(
                mapOf<Pair<String?, String>, Duration>(("CI" to "test") to 120.seconds),
                api.previousDurations(PullSubject),
            )
        }

    @Test
    fun readsNoDurationsWhenBaseBranchHasNoChecks() =
        runTest {
            val api = api(checksResponse(), base = """{"data": {"repository": {"pullRequest": {"baseRef": null}}}}""")

            assertEquals(emptyMap(), api.previousDurations(PullSubject))
        }

    @Test
    fun readsEveryPageOfChangedPaths() =
        runTest {
            val api =
                api(
                    checksResponse(),
                    files = listOf(nodes("""{"path": "a.kt"}""", next = "c1"), nodes("""{"path": "b.kt"}""")),
                )

            assertEquals(listOf("a.kt", "b.kt"), api.changedPaths(PullSubject))
        }

    @Test
    fun usesAnnotationOfFailureFirst() =
        runTest {
            annotations =
                """[{"path": "ui/diff/DiffLine.kt", "start_line": 26, "annotation_level": "failure", "message": "hanging を宣言した行と使う行が離れています"},
                   {"path": "ui/diff/DiffLine.kt", "start_line": 32, "annotation_level": "warning", "message": "警告"},
                   {"path": ".github", "start_line": 9, "annotation_level": "failure", "message": "Process completed with exit code 1."}]"""

            val cause = cause(job("lint", "FAILURE", jobId = 11))

            assertEquals(
                Cause(
                    lines = listOf("hanging を宣言した行と使う行が離れています"),
                    place = CausePlace("ui/diff/DiffLine.kt", 26, DiffPosition("ui/diff/DiffLine.kt", line = 26)),
                ),
                cause,
            )
            assertEquals("DiffLine.kt:26", cause?.place?.label)
        }

    @Test
    fun doesNotLinkAnnotationOfFileOutsideOfPull() =
        runTest {
            annotations =
                """[{"path": "docs/Other.md", "start_line": 3, "annotation_level": "failure", "message": "リンク切れ"}]"""

            val place = cause(job("docs", "FAILURE", jobId = 11))?.place

            assertEquals(CausePlace("docs/Other.md", 3, position = null), place)
        }

    @Test
    fun ignoresPlaceholderPathOfWorkflowAnnotation() =
        runTest {
            annotations =
                """[{"path": ".github", "start_line": 12, "annotation_level": "failure", "message": "Artifact directory does not exist"}]"""

            val cause = cause(job("upload", "FAILURE", jobId = 11))

            assertEquals(Cause(listOf("Artifact directory does not exist")), cause)
            assertEquals(0, changedCalls)
        }

    @Test
    fun showsFirstLinesOfManyAnnotations() =
        runTest {
            annotations =
                (1..120).joinToString(prefix = "[", postfix = "]") {
                    """{"path": "a/B.kt", "start_line": $it, "annotation_level": "failure", "message": "誤り $it\n詳細"}"""
                }

            val cause = cause(job("lint", "FAILURE", jobId = 11))

            assertEquals((1..6).map { "B.kt:$it 誤り $it" }, cause?.lines)
            assertEquals(114, cause?.more)
        }

    @Test
    fun readsLogWhenAnnotationsSayNothingUseful() =
        runTest {
            annotations =
                """[{"path": ".github", "start_line": 1, "annotation_level": "failure", "message": "Process completed with exit code 1."}]"""
            log =
                LogReply.Text(
                    logOf(
                        "##[group]Run ./gradlew build",
                        "##[endgroup]",
                        "e: file:///home/runner/work/octavo/octavo/shared/src/A.kt:36:13 Unresolved reference 'x'.",
                        "##[error]Process completed with exit code 1.",
                    ),
                )

            val cause = cause(job("build", "FAILURE", jobId = 11))

            assertEquals(
                listOf("e: file:///home/runner/work/octavo/octavo/shared/src/A.kt:36:13 Unresolved reference 'x'."),
                cause?.lines,
            )
            assertEquals(CausePlace("shared/src/A.kt", 36, DiffPosition("shared/src/A.kt", line = 36)), cause?.place)
        }

    @Test
    fun keepsLogLinesButNoLinkWhenFileIsNotUniqueInPull() =
        runTest {
            log = LogReply.Text(logOf("##[group]Run x", "##[endgroup]", "error: boom at B.kt:3"))
            val api =
                api(
                    checksResponse(),
                    files = listOf(nodes("""{"path": "a/B.kt"}""", """{"path": "b/B.kt"}""")),
                    logAnswer = { log },
                )

            val cause =
                api.cause(ChecksPull.repository, check(job("x", "FAILURE", jobId = 11))) {
                    api.changedPaths(PullSubject)
                }

            assertEquals(listOf("error: boom at B.kt:3"), cause?.lines)
            assertNull(cause?.place)
        }

    @Test
    fun doesNotReadChangedFilesWhenLogHasNoLocation() =
        runTest {
            log =
                LogReply.Text(
                    logOf(
                        "##[group]Run x",
                        "##[endgroup]",
                        "Timeout waiting for emulator",
                        "##[error]Process completed with exit code 1.",
                    ),
                )

            val cause = cause(job("smoke", "FAILURE", jobId = 11))

            assertEquals(listOf("Timeout waiting for emulator"), cause?.lines)
            assertEquals(0, changedCalls)
        }

    @Test
    fun readsNothingWhenLogIsGoneOrForbidden() =
        runTest {
            for (status in listOf(HttpStatusCode.NotFound, HttpStatusCode.Gone, HttpStatusCode.Forbidden)) {
                log = LogReply.Missing(status)

                assertNull(cause(job("lint", "FAILURE", jobId = 11)), "$status")
            }
        }

    @Test
    fun failsWhenOffline() =
        runTest {
            log = LogReply.Offline

            assertFailsWith<GitHubException.Offline> { cause(job("lint", "FAILURE", jobId = 11)) }
        }

    @Test
    fun readsLogWhenOnlyAnnotationIsCancellation() =
        runTest {
            // GitHub Actions は、実行マシンが止まったジョブに、この注釈だけを付ける
            annotations =
                """[{"path": ".github", "start_line": 571, "annotation_level": "failure", "message": "The operation was canceled."}]"""
            log =
                LogReply.Text(
                    logOf(
                        "##[group]Run ./gradlew verify",
                        "##[endgroup]",
                        "##[error]$SHUTDOWN",
                        "##[error]The operation was canceled.",
                    ),
                )

            val cause = cause(job("build", "CANCELLED", jobId = 11))

            assertEquals(listOf(SHUTDOWN), cause?.lines)
        }

    @Test
    fun readsNothingFromUnreadableAnswer() =
        runTest {
            annotations = "これは JSON ではない"

            assertNull(cause(job("lint", "FAILURE", jobId = 11)))
        }

    @Test
    fun keepsCauseWithoutLinkWhenChangedFilesCannotBeRead() =
        runTest {
            annotations =
                """[{"path": "ui/diff/DiffLine.kt", "start_line": 26, "annotation_level": "failure", "message": "長すぎる"}]"""
            val api = api(checksResponse(), logAnswer = { log })

            val cause =
                api.cause(ChecksPull.repository, check(job("lint", "FAILURE", jobId = 11))) {
                    throw GitHubException.Refused("rate limited")
                }

            assertEquals(CausePlace("ui/diff/DiffLine.kt", 26, position = null), cause?.place)
            assertEquals(listOf("長すぎる"), cause?.lines)
        }

    @Test
    fun readsOutputOfOtherApps() =
        runTest {
            checkRunOutput = """{"output": {"title": "3 件の脆弱性", "summary": "\n\nlodash 4.17.20\n  深刻度: 高\n"}}"""

            val cause = cause(appCheck("scan", checkRunId = 33))

            assertEquals(Cause(listOf("3 件の脆弱性", "lodash 4.17.20", "深刻度: 高")), cause)
        }

    @Test
    fun readsDescriptionOfCommitStatus() =
        runTest {
            assertEquals(
                Cause(listOf("カバレッジが 80% を下回った")),
                cause(statusContext("coverage", description = "カバレッジが 80% を下回った")),
            )
            assertNull(cause(statusContext("coverage")))
        }

    private fun baseResponse(contexts: String) =
        """{"data": {"repository": {"pullRequest": {"baseRef": {"target": {"statusCheckRollup": {"contexts": $contexts}}}}}}}"""

    private suspend fun cause(node: String): Cause? {
        val api = api(checksResponse(), logAnswer = { log })
        return api.cause(ChecksPull.repository, check(node)) {
            changedCalls++
            changed
        }
    }

    private suspend fun check(node: String): Check =
        api(checksResponse(node)).load(PullSubject).checks.let { it.unsuccessful.single() }

    private suspend fun api(
        checks: String,
        next: String? = null,
        base: String? = null,
        files: List<String> = emptyList(),
        logAnswer: () -> LogReply = { log },
    ): ChecksApi {
        val remaining = files.toMutableList()
        val (client, _) =
            fakeRestGitHub { request, body ->
                val path = request.url.encodedPath
                if (path == "/graphql") queries += body
                when {
                    request.url.host == dev.clomie.octavo.BLOB_HOST -> {
                        val text = (logAnswer() as LogReply.Text).text
                        serveFile(request, text.encodeToByteArray())
                    }

                    path.endsWith("/annotations") -> {
                        respond(annotations)
                    }

                    path.endsWith("/logs") -> {
                        when (val reply = logAnswer()) {
                            is LogReply.Text -> redirectToBlob()
                            is LogReply.Missing -> status(reply.status, "ログを読めない")
                            LogReply.Offline -> throw IOException("接続できない")
                        }
                    }

                    path.contains("/check-runs/") -> {
                        respond(checkRunOutput)
                    }

                    "files(first" in body -> {
                        respond("""{"data": {"repository": {"pullRequest": {"files": ${remaining.removeFirst()}}}}}""")
                    }

                    "baseRef" in body -> {
                        respond(checkNotNull(base))
                    }

                    "after: \$after" in body && "commits(last: 1)" in body -> {
                        respond(checkNotNull(next))
                    }

                    else -> {
                        respond(checks)
                    }
                }
            }
        return ChecksApi(client, CauseApi(client))
    }
}

private const val SHUTDOWN =
    "The runner has received a shutdown signal. This can happen when the runner service is stopped."

/** ジョブのログへの GitHub の応答 */
private sealed interface LogReply {
    class Text(
        val text: String,
    ) : LogReply

    class Missing(
        val status: HttpStatusCode,
    ) : LogReply

    data object Offline : LogReply
}

private const val REAL_CHECKS_RESPONSE =
    """
{"data":{"repository":{"pullRequest":{"id":"PR_kwDOWgL3Wc8AAAABZ7TRtQ","viewerDidAuthor":true,"isCrossRepository":false,"closed":true,"repository":{"viewerPermission":"ADMIN"},"commits":{"nodes":[{"commit":{"oid":"098c8cc2e8289eea91af783820a165817af8b3b8","checkSuites":{"pageInfo":{"hasNextPage":false,"endCursor":"Y3Vyc29yOnYyOpHPAAAAIIE49t0="},"nodes":[{"conclusion":"SUCCESS","workflowRun":{"databaseId":51660365766,"workflow":{"name":"CI"}}}]},"statusCheckRollup":{"contexts":{"pageInfo":{"hasNextPage":false,"endCursor":"NA"},"nodes":[{"__typename":"CheckRun","name":"build","status":"COMPLETED","conclusion":"SUCCESS","startedAt":"2026-12-24T20:19:38Z","checkSuite":{"app":{"name":"GitHub Actions"},"workflowRun":{"workflow":{"name":"CI"},"databaseId":51660365766}},"databaseId":159687836297,"detailsUrl":"https://github.com/toga4/octavo/actions/runs/51660365766/job/159687836297","completedAt":"2026-12-24T20:30:21Z","isRequired":false},{"__typename":"CheckRun","name":"apk","status":"COMPLETED","conclusion":"SUCCESS","startedAt":"2026-12-24T20:30:29Z","checkSuite":{"app":{"name":"GitHub Actions"},"workflowRun":{"workflow":{"name":"CI"},"databaseId":51660365766}},"databaseId":159693011824,"detailsUrl":"https://github.com/toga4/octavo/actions/runs/51660365766/job/159693011824","completedAt":"2026-12-24T20:30:42Z","isRequired":false},{"__typename":"CheckRun","name":"smoke","status":"COMPLETED","conclusion":"SUCCESS","startedAt":"2026-12-24T20:30:27Z","checkSuite":{"app":{"name":"GitHub Actions"},"workflowRun":{"workflow":{"name":"CI"},"databaseId":51660365766}},"databaseId":159693011822,"detailsUrl":"https://github.com/toga4/octavo/actions/runs/51660365766/job/159693011822","completedAt":"2026-12-24T20:34:37Z","isRequired":false},{"__typename":"CheckRun","name":"release","status":"COMPLETED","conclusion":"SKIPPED","startedAt":"2026-12-24T20:34:38Z","checkSuite":{"app":{"name":"GitHub Actions"},"workflowRun":{"workflow":{"name":"CI"},"databaseId":51660365766}},"databaseId":159695041710,"detailsUrl":"https://github.com/toga4/octavo/actions/runs/51660365766/job/159695041710","completedAt":"2026-12-24T20:34:37Z","isRequired":false}]}}}}]}}}}}"""
