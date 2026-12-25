package dev.clomie.octavo.feature.runs

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.actions.TestRun
import dev.clomie.octavo.core.github.RunRef
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DispatchViewModelTest : ViewModelTest() {
    /** 送った手動実行の、ワークフローのファイルと本文 */
    private val sent = mutableListOf<Pair<String, String>>()
    private val readPlaces = mutableListOf<String>()
    private var refusal: String? = null

    /** 止めているワークフロー・GitHub が登録していないワークフロー・手動で実行できないワークフローは並べない */
    @Test
    fun listsWorkflowsThatCanStart() =
        runTest {
            val state = opened().state.value

            assertEquals("main", state.branch)
            assertEquals(listOf("Audit", "Release"), state.workflows?.map { it.name })
            assertEquals("Audit", state.workflow?.name)
            assertEquals(listOf("HEAD:.github/workflows"), readPlaces)
        }

    @Test
    fun startsWithWrittenValues() =
        runTest {
            val viewModel = opened(file = "release.yaml")
            val (bump, note) =
                viewModel.state.value.workflow!!
                    .inputs
            assertFalse(viewModel.state.value.canStart)

            viewModel.perform(DispatchAction.Write(note, "直した"))
            assertTrue(viewModel.state.value.canStart)
            viewModel.perform(DispatchAction.Write(bump, "minor"))
            viewModel.perform(DispatchAction.Start)
            assertFalse(viewModel.state.value.canStart)
            advanceUntilIdle()

            val (file, body) = sent.single()
            val request = Json.parseToJsonElement(body).jsonObject
            assertEquals("release.yaml", file)
            assertEquals("main", request.getValue("ref").jsonPrimitive.content)
            // GitHub は、真偽の値も文字列で受け取る
            assertEquals(
                mapOf("bump" to "minor", "note" to "直した", "dry-run" to "true").mapValues { JsonPrimitive(it.value) },
                request.getValue("inputs").jsonObject.toMap(),
            )
            assertEquals(Started(RunRef(TestRun.repository, 6000)), viewModel.state.value.started)
            viewModel.perform(DispatchAction.Opened)
            assertNull(viewModel.state.value.started)
        }

    /** 入力欄は、ブランチによって違う。書いた値は、ブランチとワークフローを選び直しても残す */
    @Test
    fun readsInputsOfPickedBranch() =
        runTest {
            val viewModel = opened(file = "release.yaml")
            val note =
                viewModel.state.value.workflow!!
                    .inputs[1]
            viewModel.perform(DispatchAction.Write(note, "直した"))

            viewModel.perform(DispatchAction.PickBranch("feature/a"))
            assertNull(viewModel.state.value.workflows)
            assertTrue(viewModel.state.value.isLoading)
            advanceUntilIdle()

            assertEquals("refs/heads/feature/a:.github/workflows", readPlaces.last())
            assertEquals(
                "release.yaml",
                viewModel.state.value.workflow
                    ?.file,
            )
            assertEquals("直した", viewModel.state.value.valueOf(note))
            val audit =
                viewModel.state.value.workflows!!
                    .first()
            viewModel.perform(DispatchAction.PickWorkflow(audit))
            assertEquals(
                "Audit",
                viewModel.state.value.workflow
                    ?.name,
            )
        }

    @Test
    fun keepsValuesWhenGitHubRefuses() =
        runTest {
            val viewModel = opened(file = "release.yaml")
            val note =
                viewModel.state.value.workflow!!
                    .inputs[1]
            viewModel.perform(DispatchAction.Write(note, "直した"))
            refusal = "Required input 'x' not provided"

            viewModel.perform(DispatchAction.Start)
            advanceUntilIdle()

            assertEquals(refusal, viewModel.state.value.progress.error)
            assertNull(viewModel.state.value.started)
            assertEquals("直した", viewModel.state.value.valueOf(note))
            assertTrue(viewModel.state.value.canStart)
        }

    @Test
    fun findsBranchesAndEnvironments() =
        runTest {
            val viewModel = opened()

            viewModel.perform(DispatchAction.FindBranches(""))
            viewModel.perform(DispatchAction.FindEnvironments("prod"))
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals(listOf("main"), state.branches.items.map { it.name })
            assertEquals(listOf("production"), state.environments.items.map { it.name })
        }

    private suspend fun TestScope.opened(file: String? = null): DispatchViewModel {
        val gitHub =
            fakeRestGitHub { request, body ->
                val path = request.url.encodedPath.removePrefix("/repos/toga4/octavo/")
                when {
                    path.endsWith("/dispatches") -> {
                        val answer = refusal
                        if (answer != null) {
                            status(HttpStatusCode.UnprocessableEntity, answer)
                        } else {
                            sent += path.split('/').let { it[it.lastIndex - 1] } to body
                            respond("""{"workflow_run_id": 6000, "run_url": "u", "html_url": "h"}""")
                        }
                    }

                    path == "actions/workflows" -> {
                        respond(
                            """{"workflows": [${registered(1, "release")}, ${registered(2, "audit")},
                            ${registered(3, "stopped", "disabled_manually")}, ${registered(4, "push")}]}""",
                        )
                    }

                    path == "environments" -> {
                        respond("""{"environments": [{"name": "production"}, {"name": "staging"}]}""")
                    }

                    "refs(" in body -> {
                        respond("""{"data": {"repository": {"refs": ${nodes("""{"name": "main"}""")}}}}""")
                    }

                    else -> {
                        val variables = Json.parseToJsonElement(body).jsonObject.getValue("variables")
                        readPlaces +=
                            variables.jsonObject
                                .getValue("at")
                                .jsonPrimitive.content
                        respond(FILES)
                    }
                }
            }.first
        val computation = StandardTestDispatcher(testScheduler)
        val viewModel =
            DispatchViewModel(TestRun.repository, DispatchApi(gitHub, computation), RunsApi(gitHub))
        viewModel.perform(DispatchAction.Open(file))
        advanceUntilIdle()
        return viewModel
    }

    private companion object {
        fun registered(
            id: Int,
            name: String,
            state: String = "active",
        ) = """{"id": $id, "name": "$name", "path": ".github/workflows/$name.yaml", "state": "$state"}"""

        fun file(
            name: String,
            text: String,
        ) = """{"name": "$name", "object": {"text": ${JsonPrimitive(text)}}}"""

        val RELEASE =
            """
            name: Release
            on:
              workflow_dispatch:
                inputs:
                  bump:
                    required: true
                    type: choice
                    options: [patch, minor]
                  note:
                    required: true
                  dry-run:
                    type: boolean
                    default: true
            """.trimIndent()

        val FILES =
            """{"data": {"repository": {"defaultBranchRef": {"name": "main"}, "object": {"entries": [
            ${file("release.yaml", RELEASE)}, ${file("audit.yaml", "name: Audit\non: workflow_dispatch")},
            ${file("stopped.yaml", "name: Stopped\non: workflow_dispatch")},
            ${file("unknown.yaml", "name: Unknown\non: workflow_dispatch")},
            ${file("push.yaml", "name: Push\non: push")}, {"name": "scripts", "object": {}}]}}}}"""
    }
}
