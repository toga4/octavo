package dev.clomie.octavo.feature.run

import dev.clomie.octavo.FakeDownloadService
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.actions.ActionsApi
import dev.clomie.octavo.core.actions.Gate
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.TestRun
import dev.clomie.octavo.core.actions.gateResponse
import dev.clomie.octavo.core.actions.jobResponse
import dev.clomie.octavo.core.actions.jobsResponse
import dev.clomie.octavo.core.actions.runResponse
import dev.clomie.octavo.core.checks.CauseApi
import dev.clomie.octavo.core.checks.CauseState
import dev.clomie.octavo.core.checks.ChecksApi
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.download.FileDownloader
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.task.keepRefreshing
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import dev.clomie.octavo.status
import dev.clomie.octavo.testDispatcher
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RunViewModelTest : ViewModelTest() {
    private var run = runResponse(conclusion = "failure")
    private var jobs = jobsResponse(jobResponse(11, "lint", "failure"), jobResponse(12, "build"))

    /** GitHub が操作を受け付けた後に、読める内容を変える */
    private var onSend: (path: String) -> Unit = {}
    private var onRead: (path: String) -> Unit = {}
    private var gates = emptyList<String>()
    private val downloads = FakeDownloadService()
    private val settings = savedFile(serializer<DisplaySettings>(), DisplaySettings())
    private val sent = mutableListOf<Pair<String, String>>()
    private val requests = mutableListOf<String>()

    /** 終わるまで、PR を読む問い合わせに答えない */
    private var pullAnswer = CompletableDeferred(Unit)

    /** ジョブの上に入る行を後から足さないように、PR を読み終えるまで待つ */
    @Test
    fun awaitsRowsAboveJobs() =
        runTest {
            pullAnswer = CompletableDeferred()
            val viewModel = loaded { runCurrent() }
            assertNotNull(viewModel.state.value.run)
            assertTrue(viewModel.state.value.awaitsRows)

            pullAnswer.complete(Unit)
            advanceUntilIdle()

            assertEquals(false, viewModel.state.value.awaitsRows)
            assertNotNull(viewModel.state.value.pull)
        }

    /** PR とワークフローのファイルを読めなくても、ジョブを見せる */
    @Test
    fun showsJobsWithoutRows() =
        runTest {
            pullAnswer = CompletableDeferred<Unit>().apply { completeExceptionally(IOException("offline")) }

            assertEquals(false, loaded().state.value.awaitsRows)
        }

    /** 失敗の場所は、PR の差分から開く。PR に新しい push があれば、行がずれるため、実行したコミットのファイルを開く */
    @Test
    fun readsCauseAndPlaceOfFailedJob() =
        runTest {
            val viewModel = loaded()
            val lint =
                viewModel.state.value.run!!
                    .failed
                    .single()

            viewModel.perform(RunAction.Show(lint))
            viewModel.perform(RunAction.Select(lint))
            advanceUntilIdle()

            val state = viewModel.state.value
            val cause = (state.causeOf(lint) as CauseState.Found).cause
            assertEquals(listOf("長すぎる"), cause.lines)
            assertEquals(
                RunPage.Diff(PullRequestRef("toga4", "octavo", 42), DiffPosition("ui/DiffLine.kt", line = 26)),
                state.pageOf(cause.place!!),
            )
            assertEquals(
                RunPage.File(CodePlace(TestRun.repository, "7be20d1", "ui/DiffLine.kt"), LineRange(26)),
                state.copy(pull = state.pull?.copy(isLatest = false)).pageOf(cause.place),
            )
            val failure = state.handoff.failures.single()
            assertEquals(Triple("lint", "CI", "ui/DiffLine.kt"), Triple(failure.name, failure.workflow, failure.path))
            assertEquals("https://github.com/toga4/octavo/actions/runs/5000/job/11", failure.url)
            // PR と変更したファイルは、何度読み直しても 1 回だけ読む
            viewModel.refresh(byUser = true)
            advanceUntilIdle()
            assertEquals(listOf(1, 1), listOf("pull", "files").map { kind -> requests.count { it == kind } })
        }

    @Test
    fun showsNotices() =
        runTest {
            assertEquals(
                listOf(RunNotice("古い", listOf("build"))),
                loaded().state.value.notices,
            )
        }

    @Test
    fun rerunsAndShowsNewAttempt() =
        runTest {
            val viewModel = loaded()
            viewModel.perform(
                RunAction.Select(
                    viewModel.state.value.run!!
                        .failed
                        .single(),
                ),
            )
            // GitHub が新しい回を返すまでには、少し間がある
            onSend = {
                backgroundScope.launch {
                    delay(3.seconds)
                    run = runResponse("queued", conclusion = null, attempt = 2)
                    jobs = jobsResponse(jobResponse(21, "lint", conclusion = null, status = "queued"))
                }
            }

            viewModel.perform(RunAction.RerunFailed(withDebugLog = true))
            advanceTimeBy(5.seconds)
            val rerun = viewModel.state.first { it.run?.attempt == 2 }

            assertEquals(listOf("$RUN_PATH/rerun-failed-jobs" to """{"enable_debug_logging":true}"""), sent)
            assertEquals(RunState.Queued, rerun.run?.state)
            assertEquals(emptySet(), rerun.selected)
        }

    @Test
    fun sendsEveryOperation() =
        runTest {
            val viewModel = loaded()
            val lint =
                viewModel.state.value.run!!
                    .failed
                    .single()

            for (action in listOf(
                RunAction.RerunAll(withDebugLog = false),
                RunAction.RerunJob(lint),
                RunAction.Cancel(),
                RunAction.Cancel(isForced = true),
            )) {
                viewModel.perform(action)
                advanceUntilIdle()
            }

            assertEquals(
                listOf(
                    "$RUN_PATH/rerun",
                    "/repos/toga4/octavo/actions/jobs/11/rerun",
                    "$RUN_PATH/cancel",
                    "$RUN_PATH/force-cancel",
                ),
                sent.map { it.first },
            )
        }

    @Test
    fun showsReasonWhenGitHubRefuses() =
        runTest {
            val viewModel = loaded()
            onSend = { error("30 日より前の実行") }

            viewModel.perform(RunAction.RerunAll(withDebugLog = false))
            advanceUntilIdle()

            assertEquals("Unable to retry this workflow run", viewModel.state.value.progress.error)
            assertEquals(
                1,
                viewModel.state.value.run
                    ?.attempt,
            )
        }

    /** fork からの PR の実行を承認すると、始まるまで読み直す */
    @Test
    fun approvesHeldRun() =
        runTest {
            run = runResponse(conclusion = "action_required")
            jobs = jobsResponse()
            val viewModel = loaded()
            assertEquals(
                true,
                viewModel.state.value.run
                    ?.awaitsApproval,
            )
            onSend = { run = runResponse("queued", conclusion = null) }

            viewModel.perform(RunAction.Approve)
            advanceUntilIdle()

            assertEquals(listOf("$RUN_PATH/approve" to "{}"), sent)
            assertEquals(
                RunState.Queued,
                viewModel.state.value.run
                    ?.state,
            )
        }

    /** 承認すると、待っているものが無くなるまで読み直す */
    @Test
    fun approvesWaitingEnvironments() =
        runTest {
            run = runResponse("waiting", conclusion = null)
            jobs = jobsResponse(jobResponse(11, "publish", conclusion = null, status = "waiting"))
            val team = """{"type": "Team", "reviewer": {"id": 2, "name": "Ops", "slug": "ops"}}"""
            gates =
                listOf(
                    gateResponse(7, "production"),
                    gateResponse(8, "staging", canApprove = false, team),
                    gateResponse(9, "canary", canApprove = true, reviewer = null, waitMinutes = 30),
                )
            val viewModel = loaded()
            assertEquals(
                listOf(
                    Gate(7, "production", listOf("toga4"), canReview = true, opensAt = null),
                    Gate(8, "staging", listOf("ops"), canReview = false, opensAt = null),
                    // 承認する人がいなければ、時間が経つのを待つだけで、承認はできない
                    Gate(9, "canary", emptyList(), canReview = false, Instant.parse("2026-01-01T00:30:00Z")),
                ),
                viewModel.state.value.gates,
            )
            onSend = { gates = gates.drop(1) }

            viewModel.perform(RunAction.Review(setOf(7), isApproved = true, "出してよい"))
            advanceUntilIdle()

            val body = """{"environment_ids":[7],"state":"approved","comment":"出してよい"}"""
            assertEquals(listOf("$RUN_PATH/pending_deployments" to body), sent)
            assertEquals(
                listOf("staging", "canary"),
                viewModel.state.value.gates
                    .map { it.environment },
            )
            viewModel.perform(RunAction.Review(setOf(8), isApproved = false, ""))
            advanceUntilIdle()
            assertEquals("""{"environment_ids":[8],"state":"rejected","comment":""}""", sent.last().second)
        }

    @Test
    fun downloadsArtifact() =
        runTest {
            val viewModel = loaded()
            val (screens, old) = viewModel.state.value.artifacts
            assertEquals(Triple("screens", 22_400_000L, false), Triple(screens.name, screens.bytes, screens.isExpired))
            assertTrue(old.isExpired)

            val file = screens.toFile(TestRun.repository)
            viewModel.perform(RunAction.Download(file))
            advanceUntilIdle()

            assertEquals(listOf(BLOB to "screens.zip"), downloads.started)
            assertEquals(mapOf(file.key to DownloadState.Saved), viewModel.state.value.downloads)
            viewModel.perform(RunAction.CancelDownload(file))
            advanceUntilIdle()
            assertEquals(emptyMap(), viewModel.state.value.downloads)
        }

    /** GitHub は最後の回の成果物だけを返すため、前の回の成果物として見せない */
    @Test
    fun hidesArtifactsOfPastAttempt() =
        runTest {
            run = runResponse(attempt = 2)
            val viewModel = loaded()
            assertEquals(2, viewModel.state.value.artifacts.size)
            // 前の回の応答だけを変える
            onRead =
                { path ->
                    if ("/attempts/1" in path) run = runResponse(attempt = 1) else run = runResponse(attempt = 2)
                }

            viewModel.perform(RunAction.ShowAttempt(1))
            advanceUntilIdle()

            assertEquals(emptyList(), viewModel.state.value.artifacts)
        }

    @Test
    fun showsPastAttempt() =
        runTest {
            run = runResponse(attempt = 2)
            val viewModel = loaded()

            viewModel.perform(RunAction.ShowAttempt(1))
            advanceUntilIdle()
            assertEquals("$RUN_PATH/attempts/1/jobs", requests.last { it.endsWith("/jobs") })
            assertEquals(1, viewModel.state.value.attempt)

            viewModel.perform(RunAction.ShowAttempt(2))
            advanceUntilIdle()
            assertNull(viewModel.state.value.attempt)
            assertEquals("$RUN_PATH/jobs", requests.last { it.endsWith("/jobs") })
        }

    @Test
    fun keepsRefreshingWhileRunning() =
        runTest {
            run = runResponse("in_progress", conclusion = null)
            val viewModel = loaded()
            backgroundScope.launch { viewModel.keepRefreshing() }
            runCurrent()
            run = runResponse()

            advanceTimeBy(21.seconds)
            viewModel.state.first { it.run?.state == RunState.Passed }
            val count = requests.size
            advanceTimeBy(60.seconds)

            assertEquals(count, requests.size)
        }

    /** 図は、GitHub がまだ作っていないジョブも見せる。ファイルは、何度読み直しても 1 回だけ読む */
    @Test
    fun readsPlanOnce() =
        runTest {
            run = runResponse("in_progress", conclusion = null)
            val viewModel = loaded()
            viewModel.refresh(byUser = true)
            advanceUntilIdle()

            val state = viewModel.state.value
            val graph = state.plan!!.toGraph(state.run!!)!!

            assertEquals(listOf(listOf("lint", "build"), listOf("release")), graph.columns.map { it.map(JobBox::id) })
            assertEquals(
                RunState.Queued,
                graph.boxes
                    .last()
                    .rows
                    .single()
                    .state,
            )
            assertEquals(CodePlace(TestRun.repository, "7be20d1", ".github/workflows/ci.yaml"), state.run.file)
            assertEquals(
                listOf("definition 7be20d1:.github/workflows/ci.yaml"),
                requests.filter { it.startsWith("definition") },
            )
        }

    /** このイベントは、PR のコミットではなく、既定のブランチのワークフローで動く */
    @Test
    fun readsPlanOfTargetFromDefaultBranch() =
        runTest {
            run = runResponse(event = "pull_request_target")

            assertTrue(loaded().state.value.plan != null)

            assertTrue("definition HEAD:.github/workflows/ci.yaml" in requests)
        }

    @Test
    fun hidesPlanOfRunWithoutFile() =
        runTest {
            run = runResponse(event = "dynamic", path = "dynamic/dependabot/dependabot-updates")

            assertNull(loaded().state.value.plan)

            assertEquals(emptyList(), requests.filter { it.startsWith("definition") })
        }

    @Test
    fun keepsGraphForNextRun() =
        runTest {
            val viewModel = loaded()
            viewModel.perform(RunAction.ShowGraph(true))
            advanceUntilIdle()

            assertTrue(viewModel.state.value.showsGraph)
            assertTrue(loaded().state.value.showsGraph)
        }

    /** [wait] の中で時刻を進めると、答えない問い合わせは、時間切れで失敗する */
    private suspend fun TestScope.loaded(wait: TestScope.() -> Unit = { advanceUntilIdle() }): RunViewModel {
        val gitHub =
            fakeRestGitHub { request, body ->
                val path = request.url.encodedPath
                if (request.method == HttpMethod.Post && path != "/graphql") {
                    sent += path to body
                    try {
                        onSend(path)
                        respond("{}", HttpStatusCode.Created)
                    } catch (_: IllegalStateException) {
                        status(HttpStatusCode.Forbidden, "Unable to retry this workflow run")
                    }
                } else {
                    answer(path, body)
                }
            }.first
        val viewModel =
            RunViewModel(
                TestRun,
                RunApi(gitHub, testDispatcher()),
                ActionsApi(gitHub),
                FileDownloader(gitHub, downloads, this),
                ChecksApi(gitHub, CauseApi(gitHub, testDispatcher())),
                settings,
            )
        viewModel.refresh(byUser = false)
        wait()
        return viewModel
    }

    private suspend fun MockRequestHandleScope.answer(
        path: String,
        body: String,
    ): HttpResponseData {
        requests +=
            when {
                "associatedPullRequests" in body -> "pull"
                "files(first" in body -> "files"
                "annotationLevel" in body -> "notices"
                "expression" in body -> "definition ${DefinitionPlace.find(body)?.groupValues?.get(1)}"
                else -> path
            }
        onRead(path)
        if (path.endsWith("/zip")) return respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, BLOB))
        return respond(
            when (requests.last()) {
                "pull" -> {
                    pullAnswer.await()
                    PULL
                }

                "definition 7be20d1:.github/workflows/ci.yaml", "definition HEAD:.github/workflows/ci.yaml" -> {
                    DEFINITION
                }

                "files" -> {
                    FILES
                }

                "notices" -> {
                    NOTICES
                }

                else -> {
                    answerOfRest(path.substringAfterLast('/'))
                }
            },
        )
    }

    private fun answerOfRest(kind: String) =
        when (kind) {
            "annotations" -> ANNOTATIONS
            "jobs" -> jobs
            "artifacts" -> ARTIFACTS
            "pending_deployments" -> gates.toString()
            else -> run
        }

    private companion object {
        const val RUN_PATH = "/repos/toga4/octavo/actions/runs/5000"
        const val BLOB = "https://blob.example.com/file?sig=a%2Fb%3D"
        const val ARTIFACTS =
            """{"total_count": 2, "artifacts": [
            {"id": 1, "name": "screens", "size_in_bytes": 22400000, "expires_at": "2026-01-15T00:00:00Z"},
            {"id": 2, "name": "old", "size_in_bytes": 10, "expired": true, "expires_at": "2026-01-02T00:00:00Z"}]}"""
        const val ANNOTATIONS =
            """[{"path": "ui/DiffLine.kt", "start_line": 26, "annotation_level": "failure", "message": "長すぎる"}]"""
        val PULL =
            """{"data": {"repository": {"object": {"associatedPullRequests": ${nodes(
                """{"number": 42, "title": "PR", "state": "OPEN", "isDraft": false,
                "headRefName": "wrap-long-lines", "headRefOid": "7be20d1"}""",
            )}}}}}"""
        val FILES =
            """{"data": {"repository": {"pullRequest": {"files": ${nodes("""{"path": "ui/DiffLine.kt"}""")}}}}}"""
        val DefinitionPlace = Regex(""""at":"([^"]+)"""")
        const val DEFINITION =
            """{"data": {"repository": {"object": {"text": "jobs:\n  lint: {}\n  build: {}\n  release:\n    needs: [lint, build]"}}}}"""
        val NOTICES =
            """{"data": {"nodes": [null, {"annotations": ${nodes(
                """{"annotationLevel": "WARNING", "message": "古い"}""",
            )}}]}}"""
    }
}
