package dev.clomie.octavo.feature.repositories

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.repository.PinnedRepositories
import dev.clomie.octavo.fakeGitHub
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RepositoriesViewModelTest : ViewModelTest() {
    private val pinned = savedFile(serializer<PinnedRepositories>(), PinnedRepositories())
    private var statuses = { ids: List<String> -> statusesResponse(*ids.map { statusNode(it) }.toTypedArray()) }
    private val requested = mutableListOf<List<String>>()

    @Test
    fun readsStatusesOfVisibleRowsOnce() =
        runTest {
            val viewModel = loaded()

            viewModel.show(listOf("toga4/octavo", "nagi/api"))
            viewModel.show(listOf("nagi/api", "nagi/web"))
            advanceUntilIdle()

            assertEquals(listOf(listOf("toga4/octavo", "nagi/api"), listOf("nagi/web")), requested)
            assertEquals(3, viewModel.state.value.statuses.size)
            // 読み直すと、見えている行の状態も新しくする
            viewModel.refresh(byUser = true)
            advanceUntilIdle()
            assertEquals(listOf("nagi/api", "nagi/web"), requested.last())
        }

    @Test
    fun retriesStatusesWhenShownAgain() =
        runTest {
            val viewModel = loaded()
            val works = statuses
            statuses = { """{"errors": [{"message": "Something went wrong"}]}""" }
            viewModel.show(listOf("nagi/api"))
            advanceUntilIdle()
            assertEquals(null, viewModel.state.value.progress.error)

            statuses = works
            viewModel.show(listOf("nagi/api"))
            advanceUntilIdle()

            assertEquals(setOf("nagi/api"), viewModel.state.value.statuses.keys)
        }

    @Test
    fun findsByNameAndSeparatesPinned() =
        runTest {
            pinned.update { it.toggle(RepositoryRef("nagi", "web")) }
            val state = loaded().state.value

            fun names(word: String) = state.find(word).toList().map { items -> items.map { "${it.ref}" } }
            assertEquals(listOf(listOf("nagi/web"), listOf("toga4/octavo", "nagi/api")), names(""))
            assertEquals(listOf(listOf("nagi/web"), listOf("nagi/api")), names("NAGI/"))
            assertEquals(listOf(emptyList(), listOf("toga4/octavo")), names("oct"))
        }

    private suspend fun TestScope.loaded(): RepositoriesViewModel {
        val gitHub =
            fakeGitHub { body ->
                if ("viewer" in body) {
                    repositoriesResponse(
                        repositoryNode("toga4", "octavo"),
                        repositoryNode("nagi", "api"),
                        repositoryNode("nagi", "web"),
                    )
                } else {
                    val ids = Regex("""[a-z0-9]+/[a-z]+""").findAll(body.substringAfter("\"ids\"")).map { it.value }
                    ids.toList().also { requested += it }.let(statuses)
                }
            }
        val viewModel = RepositoriesViewModel(RepositoriesApi(gitHub), pinned)
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }
}
