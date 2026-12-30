package dev.clomie.octavo.feature.checks

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.actions.ActionsApi
import dev.clomie.octavo.core.checks.CauseApi
import dev.clomie.octavo.core.checks.CauseState
import dev.clomie.octavo.core.checks.ChecksApi
import dev.clomie.octavo.core.checks.ChecksPull
import dev.clomie.octavo.core.checks.ChecksSubject
import dev.clomie.octavo.core.checks.CommitSubject
import dev.clomie.octavo.core.checks.PullSubject
import dev.clomie.octavo.core.checks.appCheck
import dev.clomie.octavo.core.checks.checksResponse
import dev.clomie.octavo.core.checks.commitChecksResponse
import dev.clomie.octavo.core.checks.job
import dev.clomie.octavo.core.checks.statusContext
import dev.clomie.octavo.core.checks.suite
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.task.keepRefreshing
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import dev.clomie.octavo.status
import dev.clomie.octavo.testDispatcher
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class ChecksViewModelTest : ViewModelTest() {
    private var checks = checksResponse(job("lint", "FAILURE", jobId = 11), job("build"))
    private val annotations =
        mutableMapOf<Long, String>(
            11L to
                """[{"path": "ui/diff/DiffLine.kt", "start_line": 26, "annotation_level": "failure", "message": "長すぎる"}]""",
        )
    private var isOffline = false
    private val notes = savedFile(serializer<Notes>(), Notes())

    /** 次の読み込みに返す応答。空になれば、[checks] を返す */
    private val queuedChecks = mutableListOf<String>()
    private val requests = mutableListOf<String>()

    @Test
    fun readsCauseOnlyOnceForEachCheck() =
        runTest {
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val loaded = viewModel.state.first { it.checks != null && !it.progress.isLoading }
            val lint = loaded.checks!!.failed.single()
            // 一覧を読んだだけでは、原因は読まない
            assertEquals(emptyMap(), loaded.causes)
            assertEquals(0, requests.count { it.endsWith("/annotations") })

            viewModel.perform(ChecksAction.Show(lint))
            assertEquals(
                CauseState.Loading,
                viewModel.state.value.causes
                    .getValue(lint.id),
            )
            val found = viewModel.state.first { it.causes[lint.id] is CauseState.Found }

            val cause = (found.causes.getValue(lint.id) as CauseState.Found).cause
            assertEquals(listOf("長すぎる"), cause.lines)
            // 読み直しても、見えているだけでも、同じチェックの原因は読み直さない
            viewModel.refresh(byUser = true)
            runCurrent()
            viewModel.perform(
                ChecksAction.Show(
                    viewModel.state.value.checks!!
                        .failed
                        .single(),
                ),
            )
            runCurrent()
            assertEquals(1, requests.count { it.endsWith("/annotations") })
        }

    @Test
    fun readsChangedFilesOnceForEveryCause() =
        runTest {
            checks = checksResponse(job("lint", "FAILURE", jobId = 11), job("docs", "FAILURE", jobId = 12))
            annotations[12L] =
                """[{"path": "docs/A.md", "start_line": 1, "annotation_level": "failure", "message": "リンク切れ"}]"""
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val failed =
                viewModel.state
                    .first { it.checks != null }
                    .checks!!
                    .failed

            failed.forEach { viewModel.perform(ChecksAction.Show(it)) }
            viewModel.state.first { state -> failed.all { state.causes[it.id] is CauseState.Found } }

            assertEquals(1, requests.count { it == "graphql:files" })
            val places =
                viewModel.state.value.causes.values
                    .map { ((it as CauseState.Found).cause.place)?.position }
            assertEquals(setOf<DiffPosition?>(DiffPosition("ui/diff/DiffLine.kt", line = 26), null), places.toSet())
        }

    /** PR に含まれないコミットでも、原因をそのコミットの差分の行と結び付ける */
    @Test
    fun readsCauseOfCommit() =
        runTest {
            checks = commitChecksResponse(job("lint", "FAILURE", jobId = 11))
            writeNotes("a.kt")
            val viewModel = viewModel(CommitSubject)
            viewModel.refresh(byUser = false)
            val lint =
                viewModel.state
                    .first { it.checks != null }
                    .checks!!
                    .failed
                    .single()

            viewModel.perform(ChecksAction.Show(lint))
            viewModel.perform(ChecksAction.Select(lint.id))
            val state = viewModel.state.first { it.causes[lint.id] is CauseState.Found }

            val cause = (state.causes.getValue(lint.id) as CauseState.Found).cause
            assertEquals(DiffPosition("ui/diff/DiffLine.kt", line = 26), cause.place?.position)
            // PR に書いたコメントは、混ぜない
            assertEquals(emptyList(), state.handoff.notes)
            assertEquals(listOf("lint"), state.handoff.failures.map { it.name })
        }

    @Test
    fun keepsListAndOffersRetryWhenCauseCannotBeRead() =
        runTest {
            checks = checksResponse(job("lint", "FAILURE", jobId = 11))
            annotations.clear()
            isOffline = true
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val lint =
                viewModel.state
                    .first { it.checks != null }
                    .checks!!
                    .failed
                    .single()

            viewModel.perform(ChecksAction.Show(lint))
            val failed = viewModel.state.first { it.causes[lint.id] == CauseState.Retry }

            // 一覧は見えたままで、画面全体の失敗にはしない
            assertNull(failed.progress.error)
            assertEquals(1, failed.checks?.failed?.size)

            isOffline = false
            viewModel.perform(ChecksAction.Retry(lint))
            viewModel.state.first { it.causes[lint.id] == CauseState.Missing }
        }

    @Test
    fun selectsFailuresToHandAndDropsOnesThatNoLongerFail() =
        runTest {
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val lint =
                viewModel.state
                    .first { it.checks != null }
                    .checks!!
                    .failed
                    .single()
            viewModel.perform(ChecksAction.Show(lint))
            viewModel.state.first { it.causes[lint.id] is CauseState.Found }

            viewModel.perform(ChecksAction.Select(lint.id))

            val handed =
                viewModel.state.value.handoff.failures
                    .single()
            assertEquals("lint", handed.name)
            assertEquals(listOf("長すぎる"), handed.excerpt)
            assertEquals("ui/diff/DiffLine.kt" to 26, handed.path to handed.line)
            assertEquals("https://github.com/toga4/octavo/actions/runs/5000/job/11", handed.url)

            viewModel.perform(ChecksAction.Select(lint.id))
            assertEquals(emptyList(), viewModel.state.value.handoff.failures)

            // 選んだ後に成功したチェックの印は外れる
            viewModel.perform(ChecksAction.Select(lint.id))
            checks = checksResponse(job("lint", "SUCCESS", jobId = 13))
            viewModel.refresh(byUser = true)
            viewModel.state.first { it.checks?.failed?.isEmpty() == true }
            assertEquals(emptySet(), viewModel.state.value.selected)
        }

    @Test
    fun rerunsJobAndReloads() =
        runTest {
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val lint =
                viewModel.state
                    .first { it.checks != null }
                    .checks!!
                    .failed
                    .single()

            checks = checksResponse(job("lint", conclusion = null, jobId = 14, completedAt = null), job("build"))
            viewModel.perform(ChecksAction.Rerun(lint))
            testScheduler.advanceTimeBy(3.seconds)
            val rerun = viewModel.state.first { it.checks?.running?.isNotEmpty() == true }

            assertTrue("post:/repos/toga4/octavo/actions/jobs/11/rerun" in requests)
            assertEquals(emptyList(), rerun.checks?.failed)
        }

    @Test
    fun readsAgainWhenRerunIsNotYetVisible() =
        runTest {
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val lint =
                viewModel.state
                    .first { it.checks != null && !it.progress.isLoading }
                    .checks!!
                    .failed
                    .single()

            // GitHub が再実行を一覧に反映するまで、最初の読み直しは失敗のままである
            queuedChecks += checksResponse(job("lint", "FAILURE", jobId = 11), job("build"))
            checks = checksResponse(job("lint", conclusion = null, jobId = 14, completedAt = null), job("build"))
            viewModel.perform(ChecksAction.Rerun(lint))
            testScheduler.advanceTimeBy(5.seconds)
            viewModel.state.first { it.hasRunning }

            assertEquals(3, requests.count { it == "graphql:checks" })
        }

    /** 失敗が無くても、すべてのジョブを再実行できる */
    @Test
    fun rerunsEveryJob() =
        runTest {
            checks =
                checksResponse(
                    job("a", jobId = 1, runId = 100),
                    job("b", "SKIPPED", jobId = 2, runId = 100),
                    job("c", jobId = 3, runId = 200, workflow = "Nightly"),
                    job("d", conclusion = null, jobId = 4, runId = 200, workflow = "Nightly", completedAt = null),
                )
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val loaded = viewModel.state.first { it.checks != null && !it.progress.isLoading }.checks!!
            assertEquals(listOf("a", "b"), loaded.rerunnable.map { it.name })

            viewModel.perform(ChecksAction.RerunAll())
            testScheduler.advanceTimeBy(3.seconds)
            viewModel.state.first { !it.progress.isChanging && requests.any { r -> r.startsWith("post:") } }

            assertEquals(
                listOf("post:/repos/toga4/octavo/actions/runs/100/rerun"),
                requests.filter { it.startsWith("post:") },
            )
        }

    @Test
    fun rerunsFailedJobsOncePerRunAndSkipsRunsStillRunning() =
        runTest {
            checks =
                checksResponse(
                    job("a", "FAILURE", jobId = 1, runId = 100),
                    job("b", "FAILURE", jobId = 2, runId = 100),
                    job("c", "FAILURE", jobId = 3, runId = 200),
                    job("d", "FAILURE", jobId = 4, runId = 300, workflow = "Nightly"),
                    job("e", conclusion = null, jobId = 5, runId = 300, workflow = "Nightly", completedAt = null),
                    appCheck("scan"),
                )
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val loaded = viewModel.state.first { it.checks != null && !it.progress.isLoading }.checks!!

            assertEquals(listOf(100L, 200L), loaded.rerunnableFailedRuns)
            assertEquals(listOf(true, true, true, false, false), loaded.failed.map { loaded.canRerun(it) })

            viewModel.perform(ChecksAction.RerunFailed())
            testScheduler.advanceTimeBy(3.seconds)
            viewModel.state.first { !it.progress.isChanging && requests.any { r -> r.startsWith("post:") } }

            assertEquals(
                listOf(
                    "post:/repos/toga4/octavo/actions/runs/100/rerun-failed-jobs",
                    "post:/repos/toga4/octavo/actions/runs/200/rerun-failed-jobs",
                ),
                requests.filter { it.startsWith("post:") },
            )
        }

    /** 1 回の操作で、待っている実行をすべて承認し、ジョブが始まるまで読み直す */
    @Test
    fun approvesHeldRuns() =
        runTest {
            val suites = nodes(suite("CI", 100, "ACTION_REQUIRED"), suite("Docs", 200, "ACTION_REQUIRED"))
            // ほかのアプリのチェックは、承認を待っている間も動く
            val scan = statusContext("scan", state = "PENDING")
            checks = checksResponse(scan, suites = suites, isFromFork = true)
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            viewModel.state.first { it.held.canApprove && !it.progress.isLoading }

            // GitHub が承認を反映するまで、最初の読み直しは待ったままである
            queuedChecks += checks
            checks = checksResponse(scan, job("build", conclusion = null, runId = 100, completedAt = null))
            viewModel.perform(ChecksAction.Approve)
            testScheduler.advanceTimeBy(5.seconds)
            val approved = viewModel.state.first { it.held.runs.isEmpty() }

            assertEquals(
                listOf(
                    "post:/repos/toga4/octavo/actions/runs/100/approve",
                    "post:/repos/toga4/octavo/actions/runs/200/approve",
                ),
                requests.filter { it.startsWith("post:") },
            )
            assertEquals(listOf("build", "scan"), approved.checks?.running?.map { it.name })
        }

    @Test
    fun keepsRefreshingWhileSomethingRuns() =
        runTest {
            checks = checksResponse(job("build", conclusion = null, completedAt = null))
            val viewModel = viewModel()
            backgroundScope.launch { viewModel.keepRefreshing() }
            viewModel.refresh(byUser = false)
            viewModel.state.first { it.hasRunning }
            assertEquals(1, requests.count { it == "graphql:checks" })

            checks = checksResponse(job("build"))
            testScheduler.advanceTimeBy(20.seconds + 1.milliseconds)
            viewModel.state.first { it.checks?.passed?.isNotEmpty() == true }
            assertEquals(2, requests.count { it == "graphql:checks" })

            // 実行中のチェックが無くなれば、問い合わせない
            testScheduler.advanceTimeBy(60.seconds)
            runCurrent()
            assertEquals(2, requests.count { it == "graphql:checks" })
        }

    @Test
    fun stopsRefreshingByItselfAfterFailure() =
        runTest {
            checks = checksResponse(job("build", conclusion = null, completedAt = null))
            val viewModel = viewModel()
            backgroundScope.launch { viewModel.keepRefreshing() }
            viewModel.refresh(byUser = false)
            viewModel.state.first { it.hasRunning }

            checks = """{"errors": [{"message": "rate limited"}]}"""
            testScheduler.advanceTimeBy(20.seconds + 1.milliseconds)
            viewModel.state.first { it.progress.error != null }
            testScheduler.advanceTimeBy(60.seconds)
            runCurrent()

            assertEquals(2, requests.count { it == "graphql:checks" })
        }

    @Test
    fun estimatesProgressFromPassedResultsOnce() =
        runTest {
            checks =
                checksResponse(
                    job("build", conclusion = null, completedAt = null),
                    job("test", conclusion = null, completedAt = null, startedAt = "2026-01-01T01:00:00Z"),
                    job("test", "SUCCESS", completedAt = "2026-01-01T00:03:00Z"),
                    // 途中で失敗した、新しい結果の所要時間は使わない
                    job("test", "FAILURE", startedAt = "2026-01-01T00:30:00Z", completedAt = "2026-01-01T00:31:00Z"),
                )
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val state = viewModel.state.first { it.previousDurations.isNotEmpty() }
            viewModel.refresh(byUser = true)
            viewModel.state.first { !it.progress.isLoading }
            runCurrent()

            val running = state.checks!!.running.associateBy { it.name }
            // 同じコミットでやり直す前の、成功した結果と、ベースブランチの結果
            assertEquals(180.seconds, state.previousDurationOf(running.getValue("test")))
            assertEquals(90.seconds, state.previousDurationOf(running.getValue("build")))
            assertEquals(1, requests.count { it == "graphql:base" })
        }

    /** コピーした後も、押した画面では数が変わらない。コピーするものを選び直したら、もうコピーしたコメントは入れない */
    @Test
    fun handsNotesWithFailures() =
        runTest {
            writeNotes("b.kt", "a.kt")
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            val loaded = viewModel.state.first { it.checks != null && it.notes.isNotEmpty() }
            val lint = loaded.checks!!.failed.single()
            viewModel.perform(ChecksAction.Select(lint.id))
            val handoff = viewModel.state.value.handoff
            assertEquals(listOf("a.kt", "b.kt"), handoff.notes.map { it.path })
            assertEquals(3, handoff.count)

            viewModel.perform(ChecksAction.Hand(handoff.noteIds))
            viewModel.state.first { state -> state.notes.all { it.isHanded } }
            assertEquals(handoff.noteIds, viewModel.state.value.handoff.noteIds)

            viewModel.perform(ChecksAction.Select(lint.id))
            assertEquals(0, viewModel.state.value.handoff.count)
        }

    /** ほかの人の PR のコメントは、レビューで送る */
    @Test
    fun keepsNotesForReviewOfOthers() =
        runTest {
            checks = checksResponse(job("lint", "FAILURE", jobId = 11), isMine = false)
            writeNotes("a.kt")
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)

            val state = viewModel.state.first { it.checks != null && it.notes.isNotEmpty() }

            assertEquals(emptyList(), state.handoff.notes)
        }

    private suspend fun writeNotes(vararg paths: String) {
        for (path in paths) {
            notes.update { it.add(ChecksPull, "head", path, NoteAnchor(DiffSide.After, 1, 1, listOf("a")), "直して") }
        }
    }

    private suspend fun viewModel(subject: ChecksSubject = PullSubject): ChecksViewModel {
        val gitHub =
            fakeRestGitHub { request, body ->
                val kind = kindOf(request, body)
                requests += kind
                if (isOffline && kind.endsWith("/annotations")) throw IOException("接続できない")
                answer(kind)
            }.first
        val api = ChecksApi(gitHub, CauseApi(gitHub, testDispatcher()))
        return ChecksViewModel(subject, api, ActionsApi(gitHub), notes)
    }

    /** 要求の種類。`requests` に残して、読み込みの回数を数える */
    private fun kindOf(
        request: HttpRequestData,
        body: String,
    ): String {
        val path = request.url.encodedPath
        return when {
            request.method == HttpMethod.Post && path != "/graphql" -> "post:$path"
            path != "/graphql" -> path
            "files(first" in body -> "graphql:files"
            "baseRef" in body -> "graphql:base"
            else -> "graphql:checks"
        }
    }

    private fun MockRequestHandleScope.answer(kind: String): HttpResponseData =
        when {
            kind.startsWith("post:") -> respond("", HttpStatusCode.Created)
            kind == "graphql:files" -> respond(CHANGED_FILES)
            kind == "graphql:base" -> respond(BASE_CHECKS)
            kind == "graphql:checks" -> respond(queuedChecks.removeFirstOrNull() ?: checks)
            kind.endsWith("/annotations") -> respond(annotationsOf(kind))
            kind.endsWith("/commits/7be20d1") -> respond("""{"files": [{"filename": "ui/diff/DiffLine.kt"}]}""")
            kind.endsWith("/logs") -> status(HttpStatusCode.Gone, "expired")
            else -> error("想定しない要求: $kind")
        }

    private fun annotationsOf(path: String) =
        annotations[path.substringBefore("/annotations").substringAfterLast('/').toLong()] ?: "[]"

    private companion object {
        val CHANGED_FILES =
            """{"data": {"repository": {"pullRequest": {"files": ${nodes("""{"path": "ui/diff/DiffLine.kt"}""")}}}}}"""

        /** ベースブランチで 1 分 30 秒かかったチェック */
        val BASE_CHECKS =
            """{"data": {"repository": {"pullRequest": {"baseRef": {"target": {"statusCheckRollup": {"contexts":
            ${nodes(job("build", completedAt = "2026-01-01T00:01:30Z"))}}}}}}}}"""
    }
}
