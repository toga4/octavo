package dev.clomie.octavo.feature.overview

import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.checks.job
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.code.DocumentApi
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.Site
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.nodes
import dev.clomie.octavo.status
import dev.clomie.octavo.testDispatcher
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class OverviewViewModelTest : ViewModelTest() {
    private val octavo = RepositoryRef("toga4", "octavo")
    private var overview = overviewResponse()

    /** star の付け外しへの答え */
    private var starred = """{"data": {"addStar": {"clientMutationId": null}}}"""

    /** 読んだ REST のパスの終わりと、送った mutation の名前 */
    private val asked = mutableListOf<String>()

    /** 終わるまで、後から読むものに答えない */
    private var details = CompletableDeferred(Unit)

    /** チェックの続きを、完了するまで待たせる。null なら、チェックは 1 ページに収まる */
    private var restOfChecks: CompletableDeferred<Unit>? = null

    /** コミットの数を読めなくする */
    private var isHistoryBroken = false

    /** 失敗させる REST のパスの終わり */
    private val failures = mutableMapOf<String, HttpStatusCode>()

    @Test
    fun showsOverview() =
        runTest {
            val state = loadedViewModel().state.value

            val overview = assertNotNull(state.overview)
            assertEquals(Site("octavo.example.com", "https://octavo.example.com/"), overview.about.site)
            assertEquals(listOf("kotlin", "android"), overview.about.topics)
            assertEquals("nagi/octavo", overview.about.traits.source)
            assertEquals(
                listOf("Kotlin 80.0%", "Shell 20.0%"),
                overview.languages.map { "${it.language.name} ${it.text}" },
            )
            assertEquals("hana-k", overview.latest?.author?.name)
            assertEquals("main", overview.latest?.root?.revision)
            assertEquals("README.md", state.readme?.path)
            assertNull(state.error)
        }

    @Test
    fun fillsDetails() =
        runTest {
            val state = loadedViewModel().state.value
            val details = state.details
            val credits = assertNotNull(state.credits)

            assertEquals(560, details.commits)
            assertEquals(1, details.checks?.passed)
            assertEquals(ReleaseRef(octavo, "v0.1.202"), state.overview?.release?.ref)
            assertEquals(97, details.releases)
            assertEquals(
                listOf("hana-k" to true, "dependabot[bot]" to false),
                credits.contributors.map { it.name to it.hasPage },
            )
            assertEquals(License("MIT License", "LICENSE"), credits.license)
        }

    /** README の上に入る行を後から足さないように、貢献した人とライセンスを待つ。README のほうが早ければ、待つのをやめる */
    @Test
    fun awaitsCredits() {
        val overview = OverviewUiState()
        assertNull(overview.shownCredits)

        val document = Document("README.md", url = "https://github.com/toga4/octavo/blob/main/README.md", emptyList())
        assertEquals(OverviewCredits(), overview.copy(readme = document).shownCredits)
    }

    /** 大きいリポジトリでは、後から読むものに時間がかかる */
    @Test
    fun showsReadmeBeforeDetails() =
        runTest {
            details = CompletableDeferred()
            val viewModel = loadedViewModel()

            assertNotNull(viewModel.state.value.readme)
            assertEquals(OverviewDetails(), viewModel.state.value.details)
            details.complete(Unit)
            runCurrent()
            assertEquals(560, viewModel.state.value.details.commits)
        }

    /** チェックの多いコミットでも、1 ページ目までの結果とほかの数を先に見せる。読み直すときは、途中の結果に戻さない */
    @Test
    fun showsFirstChecksBeforeRest() =
        runTest {
            val rest = CompletableDeferred<Unit>()
            restOfChecks = rest
            val viewModel = loadedViewModel()
            assertEquals(1 to true, viewModel.checks)
            assertEquals(560, viewModel.state.value.details.commits)
            assertEquals(97, viewModel.state.value.details.releases)

            rest.complete(Unit)
            runCurrent()
            assertEquals(2 to false, viewModel.checks)

            restOfChecks = CompletableDeferred()
            viewModel.refresh(byUser = false)
            runCurrent()
            assertEquals(2 to false, viewModel.checks)
        }

    /** 1 つを読めなくても、ほかのものは見せる */
    @Test
    fun showsOtherDetailsWhenOneIsUnreadable() =
        runTest {
            isHistoryBroken = true
            val state = loadedViewModel().state.value

            assertNull(state.details.commits)
            assertEquals(97, state.details.releases)
            assertNotNull(state.readme)
            assertEquals("rate limited", state.error)
        }

    /** GitHub は、大きすぎるリポジトリの貢献した人と、見つからないライセンスを、失敗で伝える */
    @Test
    fun hidesWhatGitHubDoesNotHave() =
        runTest {
            failures += mapOf("contributors" to HttpStatusCode.Forbidden, "license" to HttpStatusCode.NotFound)
            val state = loadedViewModel().state.value

            assertEquals(OverviewCredits(), state.credits)
            assertEquals(560, state.details.commits)
            assertNull(state.error)
        }

    /** 通信が戻れば読めるものは、無いものとして隠さない */
    @Test
    fun tellsTemporaryFailure() =
        runTest {
            failures["contributors"] = HttpStatusCode.BadGateway
            val viewModel = loadedViewModel()
            assertEquals("Failure", viewModel.state.value.error)
            assertEquals(OverviewCredits(), viewModel.state.value.shownCredits)

            failures.clear()
            viewModel.refresh(byUser = true)
            runCurrent()

            assertNull(viewModel.state.value.error)
            assertEquals(
                2,
                viewModel.state.value.credits
                    ?.contributors
                    ?.size,
            )
        }

    @Test
    fun allowsEmptyRepository() =
        runTest {
            overview = overviewResponse(commit = null)
            val state = loadedViewModel().state.value

            assertNull(state.overview?.latest)
            assertTrue("readme" !in asked)
            assertNull(state.error)
        }

    /** 画面に戻るたびに確かめ、ブランチが進んだときだけ README を読み直す */
    @Test
    fun readsReadmeAgainOnlyAfterPush() =
        runTest {
            val viewModel = loadedViewModel()
            viewModel.refresh(byUser = false)
            runCurrent()
            assertEquals(1, asked.count { it == "readme" })

            overview = overviewResponse(commit = "abc1234")
            viewModel.refresh(byUser = false)
            runCurrent()

            assertEquals(2, asked.count { it == "readme" })
        }

    /** 応答を待たずに見せる。後から読むものの途中でも、その読み込みをやめない */
    @Test
    fun starsWhileFilling() =
        runTest {
            details = CompletableDeferred()
            val viewModel = loadedViewModel()

            viewModel.setStarred(true)
            assertEquals(13 to true, viewModel.stars)
            runCurrent()
            details.complete(Unit)
            runCurrent()

            assertEquals(13 to true, viewModel.stars)
            assertTrue("addStar" in asked)
            assertEquals(560, viewModel.state.value.details.commits)
        }

    @Test
    fun returnsStarWhenGitHubRefuses() =
        runTest {
            overview = overviewResponse(isStarred = true)
            starred = """{"errors": [{"message": "Resource not accessible"}]}"""
            val viewModel = loadedViewModel()

            viewModel.setStarred(false)
            assertEquals(11 to false, viewModel.stars)
            runCurrent()

            assertEquals(12 to true, viewModel.stars)
            assertTrue("removeStar" in asked)
            assertEquals("Resource not accessible", viewModel.state.value.error)
        }

    /** 成功したチェックの数と、途中までの結果かどうか */
    private val OverviewViewModel.checks: Pair<Int, Boolean>?
        get() =
            state.value.details.checks
                ?.let { it.passed to it.isPartial }

    private val OverviewViewModel.stars: Pair<Int, Boolean>?
        get() =
            state.value.overview
                ?.attention
                ?.let { it.popularity.stars to it.isStarred }

    private suspend fun TestScope.loadedViewModel(): OverviewViewModel {
        val gitHub =
            fakeRestGitHub { request, body ->
                val name = request.url.encodedPath.substringAfterLast('/')
                val mutation = Regex("addStar|removeStar").find(body)?.value
                if (mutation != null || name != "graphql") asked += mutation ?: name
                val failure = failures[name]
                when {
                    failure != null -> {
                        status(failure, "Failure")
                    }

                    mutation != null -> {
                        respond(starred.replace("addStar", mutation))
                    }

                    name == "readme" -> {
                        respond(README_RESPONSE)
                    }

                    name == "license" -> {
                        respond(LICENSE_RESPONSE)
                    }

                    name == "contributors" -> {
                        respond(CONTRIBUTORS_RESPONSE)
                    }

                    "stargazerCount" in body -> {
                        respond(overview)
                    }

                    else -> {
                        respond(detailsAnswer(body))
                    }
                }
            }.first
        val viewModel = OverviewViewModel(octavo, OverviewApi(gitHub), DocumentApi(gitHub, testDispatcher()))
        viewModel.refresh(byUser = false)
        runCurrent()
        return viewModel
    }

    private suspend fun detailsAnswer(body: String): String =
        when {
            "cursor-1" in body -> {
                restOfChecks?.await()
                val rest = nodes(job("test"))
                """{"data": {"node": {"id": "C_c0ffee", "statusCheckRollup": {"contexts": $rest}}}}"""
            }

            isHistoryBroken && "history" in body -> {
                """{"errors": [{"message": "rate limited"}]}"""
            }

            else -> {
                details.await()
                overviewDetailsResponse(next = if (restOfChecks == null) null else "cursor-1")
            }
        }
}
