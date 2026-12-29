package dev.clomie.octavo.feature.file

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.commit.CommitApi
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.fakeRestGitHub
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LineEditViewModelTest : ViewModelTest() {
    private val place = CodePlace(RepositoryRef("toga4", "octavo"), "main", "src/a.kt")
    private val drafts = savedFile(serializer<EditDrafts>(), EditDrafts())
    private val commits = mutableListOf<JsonObject>()
    private var createdBranches = 0
    private var isRefused = false

    /** 何も書かなければ、GitHub の Web と同じ文でコミットする */
    @Test
    fun commitsToViewedBranch() =
        runTest {
            val viewModel = editing()
            viewModel.perform(LineEditAction.SetNewBranch(false))
            assertFalse(viewModel.state.value.canCommit)
            viewModel.perform(LineEditAction.Write("B", ""))
            viewModel.perform(LineEditAction.Commit)
            advanceUntilIdle()

            assertEquals("main" to "Update a.kt", commits.single().branchAndHeadline())
            val state = viewModel.state.value
            assertNull(state.draft)
            assertEquals(Committed("main", "c0ffee2", isNewBranch = false), state.committed)
            assertEquals(EditDrafts(), drafts.state.value)
        }

    /** 既定のブランチでは、新しいブランチを初めに選んでおく */
    @Test
    fun choosesNewBranchOnDefaultBranch() =
        runTest {
            assertTrue(editing().state.value.isNewBranch)
            assertFalse(editing(isDefaultBranch = false).state.value.isNewBranch)
        }

    /** コミットを断られても、書いた文を残す。やり直しても、ブランチを 2 つ作らない */
    @Test
    fun reusesBranchAfterFailure() =
        runTest {
            val viewModel = editing()
            viewModel.perform(LineEditAction.Write("B", "幅を直す"))
            isRefused = true
            viewModel.perform(LineEditAction.Commit)
            advanceUntilIdle()
            assertNotNull(viewModel.state.value.progress.error)
            assertEquals(
                "B",
                viewModel.state.value.draft
                    ?.text,
            )

            isRefused = false
            viewModel.perform(LineEditAction.Commit)
            advanceUntilIdle()

            assertEquals(1, createdBranches)
            assertEquals("hana-k-patch-1" to "幅を直す", commits.last().branchAndHeadline())
            assertEquals(Committed("hana-k-patch-1", "c0ffee2", isNewBranch = true), viewModel.state.value.committed)
        }

    /** 閉じても書きかけを残し、同じ行をもう一度直すときに続きを書く。中身が変わった行には使わない */
    @Test
    fun continuesDraft() =
        runTest {
            val viewModel = editing()
            viewModel.perform(LineEditAction.Write("B", "幅を直す"))
            advanceUntilIdle()
            viewModel.perform(LineEditAction.Close)
            assertNull(viewModel.state.value.draft)

            val continued = editing().state.value.draft
            assertEquals("B" to "幅を直す", continued?.text to continued?.message)
            assertEquals(
                "c",
                editing(lines = LineRange(3))
                    .state.value.draft
                    ?.text,
            )
            assertEquals(
                "x",
                editing(text = listOf("a", "x", "c"))
                    .state.value.draft
                    ?.text,
            )
        }

    private suspend fun TestScope.editing(
        lines: LineRange = LineRange(2),
        text: List<String> = listOf("a", "b", "c"),
        isDefaultBranch: Boolean = true,
    ): LineEditViewModel {
        val (gitHub, _) =
            fakeRestGitHub { request, body ->
                respond(
                    when {
                        request.url.encodedPath != "/graphql" -> {
                            "a\nb\nc\n"
                        }

                        "createCommitOnBranch" in body -> {
                            commit(body)
                        }

                        "createRef" in body -> {
                            createdBranches++
                            """{"data": {"createRef": {"clientMutationId": null}}}"""
                        }

                        "refPrefix" in body -> {
                            """{"data": {"repository": {"id": "R_1", "refs": {"nodes": []}}}}"""
                        }

                        "viewer" in body -> {
                            """{"data": {"viewer": {"login": "hana-k"}}}"""
                        }

                        else -> {
                            TIP
                        }
                    },
                )
            }
        val code = SourceCode(SourceLine.readAll(place.path, text))
        val file =
            OpenedFile(place, "c0ffee", isTag = false, 6, code, canCommit = true, isDefaultBranch = isDefaultBranch)
        return LineEditViewModel(CommitApi(gitHub), drafts).apply {
            perform(LineEditAction.Open(file, lines))
            advanceUntilIdle()
        }
    }

    private fun commit(body: String): String {
        val variables =
            Json
                .parseToJsonElement(body)
                .jsonObject
                .getValue("variables")
                .jsonObject
        commits += variables.getValue("input").jsonObject
        if (isRefused) return """{"errors": [{"type": "UNPROCESSABLE", "message": "Changes must be made in a PR"}]}"""
        return """{"data": {"result": {"commit": {"oid": "c0ffee2"}}}}"""
    }

    private fun JsonObject.branchAndHeadline(): Pair<String, String> {
        val branch = getValue("branch").jsonObject.getValue("branchName")
        val headline = getValue("message").jsonObject.getValue("headline")
        return branch.jsonPrimitive.content to headline.jsonPrimitive.content
    }

    private companion object {
        const val TIP =
            """{"data": {"repository": {"ref": {"target": {"oid": "tip"}},
              "read": {"oid": "blob-1"}, "latest": {"oid": "blob-1"}}}}"""
    }
}
