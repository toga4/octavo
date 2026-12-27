package dev.clomie.octavo.feature.job

import dev.clomie.octavo.BLOB_HOST
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.actions.ActionsApi
import dev.clomie.octavo.core.actions.TestRun
import dev.clomie.octavo.core.actions.jobResponse
import dev.clomie.octavo.core.actions.runResponse
import dev.clomie.octavo.core.actions.stepResponse
import dev.clomie.octavo.core.find.FindAction
import dev.clomie.octavo.core.github.JobRef
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.redirectToBlob
import dev.clomie.octavo.serveFile
import dev.clomie.octavo.status
import dev.clomie.octavo.testDispatcher
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class JobViewModelTest : ViewModelTest() {
    private var job = failedJob
    private var run = runResponse(conclusion = "failure")
    private var log: String? = LOG
    private val requests = mutableListOf<String>()
    private val settings = savedFile(serializer<DisplaySettings>(), DisplaySettings())

    /** 失敗したジョブを開くと、すぐに最初のエラーを見せる */
    @Test
    fun opensFirstErrorOfFailedJob() =
        runTest {
            val state = loaded().state.value

            assertEquals("test" to 207, state.page?.job?.name to state.page?.runNumber)
            assertEquals(
                listOf(LogPosition(2, 2), LogPosition(2, 4), LogPosition(3, 1)),
                state.marks.hits.map { it.place },
            )
            assertEquals(LogPosition(2, 2), state.marks.shown?.place)
            assertTrue(state.openSteps.containsAll(setOf(2, 3)))
        }

    @Test
    fun movesThroughErrorsAround() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(JobAction.Find(FindAction.Move(-1)))
            assertEquals(
                LogPosition(3, 1),
                viewModel.state.value.marks.shown
                    ?.place,
            )
            viewModel.perform(JobAction.Find(FindAction.Move(1)))
            assertEquals(
                LogPosition(2, 2),
                viewModel.state.value.marks.shown
                    ?.place,
            )
            // 閉じたステップのエラーへ移ると、ステップを開く
            viewModel.perform(JobAction.ToggleStep(3))
            assertFalse(3 in viewModel.state.value.openSteps)
            viewModel.perform(JobAction.Find(FindAction.Move(-1)))
            assertTrue(3 in viewModel.state.value.openSteps)
        }

    /** 選んだ見せ方は、次に開いたログでも使う */
    @Test
    fun keepsLineDisplayForNextJob() =
        runTest {
            val viewModel = loaded()
            assertEquals(LineDisplay.Wrap, viewModel.state.value.lineDisplay)

            viewModel.perform(JobAction.SelectLineDisplay(LineDisplay.Scroll))
            advanceUntilIdle()

            assertEquals(LineDisplay.Scroll, viewModel.state.value.lineDisplay)
            assertEquals(LineDisplay.Scroll, loaded().state.value.lineDisplay)
        }

    /** 閉じたまとまりの中で見つけたら、まとまりも開く。探し終えると、エラーの行に戻る */
    @Test
    fun searchesLog() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(JobAction.Find(FindAction.Search("JAVA_HOME")))
            advanceUntilIdle()

            val found = viewModel.state.value
            assertEquals(listOf(LogPosition(2, 1)), found.marks.hits.map { it.place })
            assertEquals(setOf(LogPosition(2, 0)), found.openGroups)
            assertTrue(sectionsOf(found).itemOf(LogPosition(2, 1)) != null)

            viewModel.perform(JobAction.Find(FindAction.Search("どこにも無い")))
            advanceUntilIdle()
            assertEquals(emptyList(), viewModel.state.value.marks.hits)

            viewModel.perform(JobAction.Find(FindAction.Close))
            assertFalse(viewModel.state.value.marks.isOpen)
            assertEquals(3, viewModel.state.value.marks.hits.size)
        }

    @Test
    fun foldsGroupsAndSteps() =
        runTest {
            val viewModel = loaded()
            assertNull(sectionsOf(viewModel.state.value).itemOf(LogPosition(2, 1))?.index)

            viewModel.perform(JobAction.ToggleGroup(LogPosition(2, 0)))
            // 1 つ目のステップの見出し・2 つ目の見出し・まとまりの見出しの次
            assertEquals(3, sectionsOf(viewModel.state.value).itemOf(LogPosition(2, 1))?.index)

            viewModel.perform(JobAction.ToggleStep(2))
            assertNull(sectionsOf(viewModel.state.value).itemOf(LogPosition(2, 0))?.index)
        }

    /** 動いている間は、GitHub がログを返さない。終わったら読む */
    @Test
    fun readsLogAfterJobFinishes() =
        runTest {
            job = jobResponse(7, "test", conclusion = null, steps = stepResponse(2, "Run tests", conclusion = null))
            run = runResponse("in_progress", conclusion = null)
            val viewModel = loaded()

            assertEquals(LogState.Unfinished, viewModel.state.value.log)
            assertEquals(setOf(2), viewModel.state.value.openSteps)
            assertTrue(viewModel.isChangingItself)
            assertFalse(requests.any { it.endsWith("/logs") })

            job = failedJob
            run = runResponse(conclusion = "failure")
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            assertIs<LogState.Found>(viewModel.state.value.log)
            assertFalse(viewModel.isChangingItself)
            // 終わったジョブのログは変わらないため、読み直さない
            viewModel.refresh(byUser = true)
            advanceUntilIdle()
            assertEquals(1, requests.count { it.endsWith("/logs") })
        }

    @Test
    fun tellsWhenLogIsGone() =
        runTest {
            log = null

            val state = loaded().state.value

            assertEquals(LogState.Missing, state.log)
            assertNull(state.progress.error)
        }

    /** GitHub は、前の回のジョブの再実行を断る。変わらないジョブを、読み直し続けることもしない */
    @Test
    fun cannotRerunJobOfPastAttempt() =
        runTest {
            run = runResponse(attempt = 2)

            val viewModel = loaded()

            assertFalse(
                viewModel.state.value.page!!
                    .canRerun,
            )
            assertFalse(viewModel.isChangingItself)
            assertIs<LogState.Found>(viewModel.state.value.log)
        }

    /** ほかのジョブが動いていても、終わったジョブのログは読める */
    @Test
    fun readsLogWhileOtherJobsRun() =
        runTest {
            run = runResponse("in_progress", conclusion = null)

            val viewModel = loaded()

            assertIs<LogState.Found>(viewModel.state.value.log)
            assertFalse(
                viewModel.state.value.page!!
                    .canRerun,
            )
            assertTrue(viewModel.isChangingItself)
        }

    /** 動かし直した結果は別のジョブになるため、実行の画面を開く */
    @Test
    fun opensRunAfterRerun() =
        runTest {
            val viewModel = loaded()
            assertTrue(
                viewModel.state.value.page!!
                    .canRerun,
            )

            viewModel.perform(JobAction.Rerun)
            advanceUntilIdle()

            assertEquals("post:/repos/toga4/octavo/actions/jobs/7/rerun", requests.single { it.startsWith("post:") })
            assertTrue(viewModel.state.value.isRerun)
            viewModel.perform(JobAction.RunOpened)
            assertFalse(viewModel.state.value.isRerun)
        }

    private suspend fun TestScope.loaded(): JobViewModel {
        val gitHub =
            fakeRestGitHub { request, _ ->
                val path = request.url.encodedPath
                requests += if (request.method == HttpMethod.Post) "post:$path" else path
                val text = log
                when {
                    request.url.host == BLOB_HOST -> serveFile(request, text.orEmpty().encodeToByteArray())
                    request.method == HttpMethod.Post -> respond("{}", HttpStatusCode.Created)
                    path.endsWith("/logs") && text == null -> status(HttpStatusCode.Gone, "expired")
                    path.endsWith("/logs") -> redirectToBlob()
                    "/jobs/" in path -> respond(job)
                    else -> respond(run)
                }
            }.first
        val viewModel =
            JobViewModel(
                JobRef(TestRun, 7),
                JobApi(gitHub, testDispatcher()),
                ActionsApi(gitHub),
                settings,
                testDispatcher(),
            )
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private companion object {
        val failedJob =
            jobResponse(
                7,
                "test",
                "failure",
                steps =
                    listOf(
                        stepResponse(1, "Set up job", startedAt = "2026-01-01T00:00:10Z"),
                        stepResponse(2, "Run tests", "failure", startedAt = "2026-01-01T00:00:20Z"),
                        stepResponse(3, "Upload", "failure", startedAt = "2026-01-01T00:00:30Z"),
                    ).joinToString(),
            )
        val LOG =
            listOf(
                "10.0000000Z Prepare",
                "20.0000000Z ##[group]Run ./gradlew test",
                "20.0000000Z   JAVA_HOME: /opt/java",
                "20.0000000Z ##[endgroup]",
                "25.0000000Z LoginTest > keepsToken FAILED",
                "25.0000000Z BUILD FAILED in 5s",
                "25.0000000Z ##[error]Process completed with exit code 1.",
                "30.0000000Z ##[group]Run upload",
                "30.0000000Z ##[error]No files were found",
            ).joinToString("\n") { "2026-01-01T00:00:$it" }
    }
}
