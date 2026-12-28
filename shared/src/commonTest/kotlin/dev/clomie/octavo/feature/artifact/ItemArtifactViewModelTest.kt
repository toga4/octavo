package dev.clomie.octavo.feature.artifact

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.artifact.ItemArtifactApi
import dev.clomie.octavo.core.artifact.LoadedArtifact
import dev.clomie.octavo.core.artifact.artifactDetail
import dev.clomie.octavo.core.artifact.artifactNode
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ItemArtifactViewModelTest : ViewModelTest() {
    private val ref = ItemArtifactRef(IssueRef("toga4", "octavo", 7), 1)

    /** 一覧で読んだ名前を、読み終える前から見せる */
    @Test
    fun showsKnownName() =
        runTest {
            val node = artifactNode(1, "generic", "設計", "案", html = "<p>案</p>")
            val (gitHub, _) =
                fakeRestGitHub { request, _ ->
                    val isOne = request.url.encodedPath.endsWith("/artifacts/1")
                    respond(if (isOne) artifactDetail(node) else "[$node]")
                }
            val api = ItemArtifactApi(gitHub, StandardTestDispatcher(testScheduler))
            val _ = api.list(ref.item)

            val viewModel = ItemArtifactViewModel(ref, api)

            assertEquals("設計", viewModel.state.value.name)
            assertTrue(viewModel.state.value.showsOnlyName)

            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            assertIs<LoadedArtifact.Content.Document>(
                viewModel.state.value.loaded
                    ?.content,
            )
            assertFalse(viewModel.state.value.showsOnlyName)
        }

    @Test
    fun reportsFailure() =
        runTest {
            val (gitHub, _) = fakeRestGitHub { _, _ -> status(HttpStatusCode.NotFound, "Not Found") }
            val viewModel = ItemArtifactViewModel(ref, ItemArtifactApi(gitHub))

            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            assertNull(viewModel.state.value.name)
            assertNotNull(viewModel.state.value.progress.error)
        }
}
