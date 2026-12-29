package dev.clomie.octavo.feature.repositories

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.repository.PinnedRepositories
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RepositoriesViewModelTest : ViewModelTest() {
    private val pinned = savedFile(serializer<PinnedRepositories>(), PinnedRepositories())
    private var statuses = { ids: List<String> -> statusesResponse(*ids.map { statusNode(it) }.toTypedArray()) }
    private val requested = mutableListOf<List<String>>()

    /** チェックの続きを、完了するまで待たせる */
    private var rest = CompletableDeferred(Unit)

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

    /** 画面に出る前に、初めに見えるはずの行を読む。画面に出た後は、見えている行だけを読む */
    @Test
    fun preloadsFirstRows() =
        runTest {
            pinned.update { it.toggle(RepositoryRef("nagi", "web")) }
            val viewModel = viewModel()

            viewModel.preload()
            advanceUntilIdle()
            // 固定したものが、一覧の初めに並ぶ
            assertEquals(listOf(listOf("nagi/web", "toga4/octavo"), listOf("nagi/api")), requested)
            assertEquals(3, viewModel.state.value.statuses.size)

            viewModel.show(listOf("nagi/web"))
            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            assertEquals(listOf("nagi/web"), requested.last())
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

    /** チェックの多いリポジトリがあっても、ほかの行を待たせない。読み直すときは、読み終えた結果を途中の結果に戻さない */
    @Test
    fun showsStatusesBeforeRestOfChecks() =
        runTest {
            val viewModel = loadedWithManyChecks()
            rest = CompletableDeferred()
            viewModel.show(listOf("toga4/octavo", "nagi/api"))
            runCurrent()
            assertEquals(mapOf("toga4/octavo" to false, "nagi/api" to true), viewModel.partials)

            rest.complete(Unit)
            runCurrent()
            assertEquals(mapOf("toga4/octavo" to false, "nagi/api" to false), viewModel.partials)

            rest = CompletableDeferred()
            viewModel.refresh(byUser = false)
            runCurrent()
            assertEquals(2, requested.size)
            assertEquals(mapOf("toga4/octavo" to false, "nagi/api" to false), viewModel.partials)
        }

    /** チェックの続きを読めなければ、途中までの結果を見せ、もう一度見えたときに読み直す */
    @Test
    fun keepsPartialChecksWhenRestIsUnreadable() =
        runTest {
            val viewModel = loadedWithManyChecks()
            rest = CompletableDeferred()
            viewModel.show(listOf("nagi/api"))
            // 応答を待つ時間が切れるまで進める
            advanceUntilIdle()
            assertEquals(mapOf("nagi/api" to true), viewModel.partials)
            assertEquals(null, viewModel.state.value.progress.error)

            rest.complete(Unit)
            viewModel.show(listOf("nagi/api"))
            advanceUntilIdle()
            assertEquals(mapOf("nagi/api" to false), viewModel.partials)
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

    /** チェックの結果が、途中までのものかどうか */
    private val RepositoriesViewModel.partials get() = state.value.statuses.mapValues { it.value.checks.isPartial }

    /** nagi/api だけは、チェックが 1 ページに収まらない */
    private suspend fun TestScope.loadedWithManyChecks(): RepositoriesViewModel {
        statuses = { ids ->
            val nodes =
                ids.map { id ->
                    statusNode(id, check("build", "SUCCESS"), next = if (id == "nagi/api") "cursor-1" else null)
                }
            statusesResponse(*nodes.toTypedArray())
        }
        return loaded()
    }

    private suspend fun TestScope.loaded(): RepositoriesViewModel {
        val viewModel = viewModel()
        viewModel.refresh(byUser = false)
        advanceUntilIdle()
        return viewModel
    }

    private suspend fun viewModel(): RepositoriesViewModel {
        val gitHub =
            fakeGitHub { body ->
                when {
                    "viewer" in body -> {
                        repositoriesResponse(
                            repositoryNode("toga4", "octavo"),
                            repositoryNode("nagi", "api"),
                            repositoryNode("nagi", "web"),
                        )
                    }

                    "cursor-1" in body -> {
                        rest.await()
                        """{"data": {"node": {"id": "commit", "statusCheckRollup":
                        {"contexts": ${nodes(check("lint", "SUCCESS"))}}}}}"""
                    }

                    else -> {
                        val ids = Regex("""[a-z0-9]+/[a-z]+""").findAll(body.substringAfter("\"ids\"")).map { it.value }
                        ids.toList().also { requested += it }.let(statuses)
                    }
                }
            }
        return RepositoriesViewModel(RepositoriesApi(gitHub), pinned)
    }
}
