package dev.clomie.octavo.feature.runs

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.actions.ActionsApi
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.TestRun
import dev.clomie.octavo.core.actions.gateResponse
import dev.clomie.octavo.core.actions.runResponse
import dev.clomie.octavo.core.actions.toLabel
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.pick.ActorChoice
import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RunsViewModelTest : ViewModelTest() {
    private var runs = listOf(runResponse())
    private var isBroken = false
    private var gate = ""

    /** REST の要求。条件は、名前の順に並べる */
    private val requests = mutableListOf<String>()

    @Test
    fun readsRuns() =
        runTest {
            val run =
                loaded()
                    .state.value.runs!!
                    .items
                    .single()

            assertEquals(TestRun, run.ref)
            assertEquals(Triple("CI", 207, "wrap-long-lines"), Triple(run.workflow, run.number, run.branch))
            assertEquals(5.minutes, run.elapsed(now = Instant.DISTANT_FUTURE))
            assertEquals(listOf("runs"), requests)
        }

    @Test
    fun countsTimeOnlyWhileRunning() =
        runTest {
            val now = Instant.parse("2026-01-01T00:09:00Z")

            suspend fun elapsed(status: String): Any? {
                runs = listOf(runResponse(status, conclusion = null))
                val viewModel = loaded()
                assertTrue(viewModel.isChangingItself, status)
                return viewModel.state.value.runs!!
                    .items
                    .single()
                    .elapsed(now)
            }
            assertEquals(9.minutes, elapsed("in_progress"))
            assertNull(elapsed("queued"))
            // 承認を待つ間は、止まった時刻までの時間を見せる
            assertEquals(5.minutes, elapsed("waiting"))
            runs = listOf(runResponse())
            assertFalse(loaded().isChangingItself)
        }

    @Test
    fun sendsEveryCondition() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(
                RunsAction.Filter(
                    RunFilter(
                        Workflow(7, "CI", "ci.yaml", isActive = true),
                        RunState.Failed,
                        NameChoice("feature/a b"),
                        RunEvent.Manual,
                        ActorChoice(Actor("dependabot[bot]", avatarUrl = null, isPerson = false)),
                    ),
                ),
            )
            assertNull(viewModel.state.value.runs)
            assertTrue(viewModel.state.value.isLoading)
            advanceUntilIdle()

            assertEquals(
                "workflows/7/runs actor=dependabot[bot] branch=feature/a b event=workflow_dispatch status=failure",
                requests.last(),
            )
            assertEquals(
                1,
                viewModel.state.value.runs
                    ?.items
                    ?.size,
            )
        }

    @Test
    fun showsErrorAfterChangingFilter() =
        runTest {
            val viewModel = loaded()
            isBroken = true

            viewModel.perform(RunsAction.Filter(RunFilter(state = RunState.Failed)))
            advanceUntilIdle()

            assertEquals("Server Error", viewModel.state.value.progress.error)
            assertFalse(viewModel.state.value.isLoading)
        }

    /** 止めたワークフローは、使えるものの後ろに並べる */
    @Test
    fun findsWorkflows() =
        runTest {
            val viewModel = loaded()

            viewModel.perform(RunsAction.FindWorkflows(""))
            advanceUntilIdle()
            assertEquals(
                listOf("CI" to true, "Audit" to false, "Nightly" to false),
                viewModel.state.value.workflows.items
                    .map { it.name to it.isActive },
            )
            viewModel.perform(RunsAction.FindWorkflows("night"))
            advanceUntilIdle()

            assertEquals(
                listOf("Nightly"),
                viewModel.state.value.workflows.items
                    .map { it.name },
            )
            assertEquals(1, requests.count { it == "workflows" })
        }

    /** 何を待っているかは、実行が動いて別のものを待つまで、読み直さない */
    @Test
    fun readsWhatRunWaitsFor() =
        runTest {
            runs = listOf(runResponse("waiting", conclusion = null))
            gate = gateResponse(7, "staging")
            val viewModel = loaded()
            assertEquals("staging の承認待ち", viewModel.labels().single())

            gate = gateResponse(8, "production", canApprove = false, reviewer = null, waitMinutes = 30)
            viewModel.refresh(byUser = true)
            advanceUntilIdle()
            assertEquals("staging の承認待ち", viewModel.labels().single())
            runs = listOf(runs.single().replace("00:05:00Z", "00:06:00Z"))
            viewModel.refresh(byUser = true)
            advanceUntilIdle()

            assertEquals("production の公開待ち", viewModel.labels().single())
            assertEquals(2, requests.count { it.endsWith("pending_deployments") })
        }

    private fun RunsViewModel.labels() =
        state.value.gates.values
            .map { it.toLabel() }

    /** 消したブランチの実行も選べる。bot は GitHub の検索に出ないため、読んだ実行から足す */
    @Test
    fun findsBranchesAndPeople() =
        runTest {
            runs =
                listOf(
                    runResponse().replace(""""type": "User"""", """"type": "Bot"""").replace("toga4", "renovate[bot]"),
                )
            val viewModel = loaded()

            viewModel.perform(RunsAction.FindBranches(""))
            viewModel.perform(RunsAction.FindActors(""))
            advanceUntilIdle()
            val found = viewModel.state.value
            assertEquals(listOf("wrap-long-lines", "main"), found.branches.items.map { it.name })
            assertEquals(listOf("hana-k", "renovate[bot]"), found.actors.items.map { it.actor.name })

            viewModel.perform(RunsAction.FindBranches("ma"))
            advanceUntilIdle()
            assertEquals(
                listOf("main"),
                viewModel.state.value.branches.items
                    .map { it.name },
            )
        }

    private suspend fun TestScope.loaded(): RunsViewModel {
        val gitHub =
            fakeRestGitHub { request, body ->
                val path = request.url.encodedPath
                val paging = setOf("per_page", "page", "exclude_pull_requests")
                val query =
                    request.url.parameters
                        .entries()
                        .filter { it.key !in paging }
                        .sortedBy { it.key }
                if (path != "/graphql") {
                    val place = path.removePrefix("/repos/toga4/octavo/actions/")
                    requests += (listOf(place) + query.map { "${it.key}=${it.value.single()}" }).joinToString(" ")
                }
                when {
                    "refs(" in body -> {
                        respond(
                            """{"data": {"repository": {"refs": ${nodes("""{"name": "main"}""")}}}}""",
                        )
                    }

                    path == "/graphql" -> {
                        respond("""{"data": {"repository": {"assignableUsers": ${nodes(HANA)}}}}""")
                    }

                    isBroken -> {
                        status(HttpStatusCode.InternalServerError, "Server Error")
                    }

                    path.endsWith("/pending_deployments") -> {
                        respond("[$gate]")
                    }

                    path.endsWith("/workflows") -> {
                        respond(WORKFLOWS)
                    }

                    else -> {
                        respond("""{"total_count": 1, "workflow_runs": [${runs.joinToString()}]}""")
                    }
                }
            }.first
        val viewModel = RunsViewModel(TestRun.repository, RunsApi(gitHub), ActionsApi(gitHub))
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private companion object {
        const val HANA = """{"__typename": "User", "id": "u1", "login": "hana-k", "name": "Hana", "avatarUrl": null}"""
        const val WORKFLOWS =
            """{"total_count": 3, "workflows": [{"id": 9, "name": "Audit", "path": ".github/workflows/audit.yaml", "state": "disabled_inactivity"},
            {"id": 7, "name": "CI", "path": ".github/workflows/ci.yaml", "state": "active"},
            {"id": 8, "name": "Nightly", "path": ".github/workflows/nightly.yaml", "state": "disabled_manually"}]}"""
    }
}
