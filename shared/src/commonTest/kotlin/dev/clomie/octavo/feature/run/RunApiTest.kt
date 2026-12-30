package dev.clomie.octavo.feature.run

import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.TestRun
import dev.clomie.octavo.core.actions.jobResponse
import dev.clomie.octavo.core.actions.jobsResponse
import dev.clomie.octavo.core.actions.runResponse
import dev.clomie.octavo.core.actions.stepResponse
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class RunApiTest {
    private var last = runResponse()
    private val past = runResponse(conclusion = "failure")
    private var jobPages = listOf(jobsResponse(jobResponse(11, "build")))
    private var graphQl = "{}"
    private val requests = mutableListOf<String>()

    @Test
    fun readsRunAndJobs() =
        runTest {
            jobPages =
                listOf(
                    jobsResponse(
                        jobResponse(11, "build", steps = stepResponse(2, "make") + "," + stepResponse(1, "Set up job")),
                        jobResponse(12, "test", conclusion = null, steps = stepResponse(1, "Run tests", null)),
                        // GitHub は、動く前のジョブにも、作った時刻を started_at に入れる
                        jobResponse(13, "release", conclusion = null, status = "queued"),
                    ),
                )

            val run = api().load(TestRun, attempt = null)

            assertEquals("CI" to 207, run.workflow to run.number)
            assertEquals("長い行の見せ方を選べるようにする", run.title)
            assertEquals(Actor("toga4", "https://avatars.example.com/u/1?v=4&s=64", isPerson = true), run.actor)
            assertEquals(listOf(RunState.Passed, RunState.Running, RunState.Queued), run.jobs.map { it.state })
            assertEquals(listOf("Set up job", "make"), run.jobs[0].steps.map { it.name })
            assertEquals("Run tests", run.jobs[1].currentStep?.name)
            assertNull(run.jobs[2].startedAt)
            assertEquals(
                listOf("/repos/toga4/octavo/actions/runs/5000/jobs", RUN_PATH),
                requests.map(::pathOf).sorted().reversed(),
            )
        }

    @Test
    fun readsEveryPageOfJobs() =
        runTest {
            jobPages =
                listOf(
                    jobsResponse(*(1..100L).map { jobResponse(it, "job $it") }.toTypedArray()),
                    jobsResponse(jobResponse(101, "job 101")),
                )

            assertEquals(101, api().load(TestRun, attempt = null).jobs.size)
        }

    @Test
    fun readsPastAttempt() =
        runTest {
            last = runResponse(attempt = 2)

            val run = api().load(TestRun, attempt = 1)

            assertEquals(1 to 2, run.attempt to run.lastAttempt)
            assertEquals(RunState.Failed, run.state)
            // 動かし直せるのは、最後の回だけである
            assertFalse(run.canRerun)
            assertTrue("$RUN_PATH/attempts/1/jobs" in requests.map(::pathOf))
            assertTrue(api().load(TestRun, attempt = null).canRerun)
        }

    /** main のコミットからは、マージした PR が見つかる。その PR の実行ではない */
    @Test
    fun findsPullOfSameBranch() =
        runTest {
            graphQl =
                pulls(
                    pull(41, branch = "other", sha = "7be20d1"),
                    pull(42, branch = "wrap-long-lines", sha = "7be20d1"),
                )
            val api = api()
            val run = api.load(TestRun, attempt = null)

            assertEquals(
                RunPull(PullRequestRef("toga4", "octavo", 42), "PR 42", PullState.Merged, isLatest = true),
                api.pull(run),
            )
            assertNull(api.pull(run.copy(branch = "main")))
            assertEquals(false, api.pull(run.copy(sha = "0000000"))?.isLatest)
        }

    /** GitHub は、fork のコミットからは PR を返さない。同じ名前のブランチは、ほかの fork にもある */
    @Test
    fun findsPullOfFork() =
        runTest {
            last = runResponse(conclusion = "action_required", headRepository = "hana-k/octavo")

            fun answer(
                state: String = "OPEN",
                permission: String = "WRITE",
            ) = """{"data": {"repository": {"viewerPermission": "$permission",
                "object": {"associatedPullRequests": ${nodes()}}, "pullRequests": ${nodes(
                pull(44, branch = "wrap-long-lines", sha = "7be20d1", fork = "ren-m/octavo", state = state),
                pull(43, branch = "wrap-long-lines", sha = "7be20d1", fork = "hana-k/octavo", state = state),
            )}}}}"""
            val api = api()
            val run = api.load(TestRun, attempt = null)

            suspend fun found(answer: String): RunPull? {
                graphQl = answer
                return api.pull(run)
            }

            assertTrue(run.awaitsApproval)
            assertFalse(run.copy(lastAttempt = 2).awaitsApproval)
            // 終わっているため、取り消せない
            assertFalse(run.canCancel)
            assertEquals(
                RunPull(
                    PullRequestRef("toga4", "octavo", 43),
                    "PR 43",
                    PullState.Open,
                    isLatest = true,
                    canApprove = true,
                ),
                found(answer()),
            )
            assertEquals(false, found(answer(permission = "READ"))?.canApprove)
            assertEquals(false, found(answer(state = "CLOSED"))?.canApprove)
        }

    @Test
    fun findsNoPullOfCommitWithoutPull() =
        runTest {
            graphQl = """{"data": {"repository": {"object": null}}}"""
            val api = api()

            assertNull(api.pull(api.load(TestRun, attempt = null)))
        }

    /** 失敗したジョブの失敗は、原因として見せる。同じ注意は 1 つにまとめる */
    @Test
    fun gathersSameNotices() =
        runTest {
            graphQl =
                """{"data": {"nodes": [
                {"annotations": ${nodes(notice("WARNING", "古い"), notice("FAILURE", "exit code 1"))}},
                null,
                {"annotations": ${nodes(notice("WARNING", "古い "), notice("FAILURE", "無視した失敗"))}}]}}"""
            jobPages =
                listOf(
                    jobsResponse(
                        jobResponse(11, "lint", "failure"),
                        jobResponse(12, "hidden"),
                        jobResponse(13, "build"),
                    ),
                )
            val api = api()

            assertEquals(
                listOf(RunNotice("古い", listOf("lint", "build")), RunNotice("無視した失敗", listOf("build"))),
                api.notices(api.load(TestRun, attempt = null).jobs),
            )
        }

    /** 棒は、この回で動いたジョブだけの時間の中で描く */
    @Test
    fun placesJobsInTime() =
        runTest {
            last = runResponse(attempt = 2, startedAt = "2026-01-01T01:00:00Z")
            jobPages =
                listOf(
                    jobsResponse(
                        jobResponse(11, "carried"),
                        jobResponse(12, "lint", startedAt = at(10), completedAt = at(60)),
                        jobResponse(13, "test", conclusion = null, startedAt = at(35)),
                        jobResponse(14, "skipped", "skipped", startedAt = at(60), completedAt = at(60)),
                    ),
                )
            val run = api().load(TestRun, attempt = null)
            val now = Instant.parse(at(0)) + 110.seconds

            fun span(name: String) = run.spanOf(run.jobs.single { it.name == name }, now)
            assertNull(span("carried"))
            assertEquals(TimeSpan(0f, 0.5f), span("lint"))
            assertEquals(TimeSpan(0.25f, 1f), span("test"))
            assertNull(span("skipped"))
            assertEquals(110.seconds, run.elapsed(now))
            assertNull(run.copy(jobs = emptyList<Job>()).elapsed(now))
        }

    private fun at(second: Int) = (Instant.parse("2026-01-01T01:00:00Z") + second.seconds).toString()

    private fun pathOf(request: String) = request.substringBefore('?')

    private fun pulls(vararg pulls: String) =
        """{"data": {"repository": {"object": {"associatedPullRequests": ${nodes(*pulls)}}}}}"""

    private fun pull(
        number: Int,
        branch: String,
        sha: String,
        /** PR のブランチがある fork。fork からの PR でなければ null */
        fork: String? = null,
        state: String = "MERGED",
    ) = """{"number": $number, "title": "PR $number", "state": "$state", "isDraft": false,
        "headRefName": "$branch", "headRefOid": "$sha", "isCrossRepository": ${fork != null},
        "headRepository": {"nameWithOwner": "${fork ?: "toga4/octavo"}"}}"""

    private fun notice(
        level: String,
        message: String,
    ) = """{"annotationLevel": "$level", "message": "$message"}"""

    private suspend fun api(): RunApi {
        val gitHub =
            fakeRestGitHub { request, _ ->
                val path = request.url.encodedPath
                if (path != "/graphql") requests += path
                when {
                    path == "/graphql" -> respond(graphQl)
                    path.endsWith("/jobs") -> respond(jobPages[request.url.parameters["page"]!!.toInt() - 1])
                    "/attempts/" in path -> respond(past)
                    else -> respond(last)
                }
            }.first
        return RunApi(gitHub)
    }

    private companion object {
        const val RUN_PATH = "/repos/toga4/octavo/actions/runs/5000"
    }
}
