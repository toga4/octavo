package dev.clomie.octavo.feature.releases

import dev.clomie.octavo.FakeDownloadService
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.download.FileDownloader
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.core.release.ASSETS
import dev.clomie.octavo.core.release.ReleaseApi
import dev.clomie.octavo.core.release.ReleaseKind
import dev.clomie.octavo.core.release.releaseNode
import dev.clomie.octavo.core.release.releaseResponse
import dev.clomie.octavo.core.release.releasesResponse
import dev.clomie.octavo.fakeRestGitHub
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ReleasesViewModelTest : ViewModelTest() {
    private val repository = RepositoryRef("toga4", "octavo")
    private val downloads = FakeDownloadService()
    private var latest = releaseResponse()
    private var first = releasesResponse(releaseNode("v0.1.202", isLatest = true), releaseNode("v0.1.200"))
    private var rest = releasesResponse()

    /** 最新版は一番上に見せるため、下の一覧から除く */
    @Test
    fun showsLatestAboveOthers() =
        runTest {
            first =
                releasesResponse(
                    releaseNode("v0.2.0-beta.1", isPrerelease = true),
                    releaseNode("v0.1.202", isLatest = true),
                    releaseNode("v0.1.200", isDraft = true),
                )
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            val state = viewModel.state.value
            assertEquals("v0.1.202", state.latest?.ref?.tag)
            assertEquals(
                listOf("v0.2.0-beta.1" to ReleaseKind.Prerelease, "v0.1.200" to ReleaseKind.Draft),
                state.others.map { it.ref.tag to it.kind },
            )
            assertFalse(state.isLoading)
        }

    @Test
    fun worksWithoutRelease() =
        runTest {
            latest = """{"data": {"repository": {"release": null}}}"""
            first = releasesResponse(permission = "MAINTAIN")
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            advanceUntilIdle()

            assertNull(viewModel.state.value.latest)
            assertTrue(viewModel.state.value.canWrite)
            assertEquals(
                emptyList(),
                viewModel.state.value.releases
                    ?.items,
            )
        }

    @Test
    fun readsMore() =
        runTest {
            val page = List(PagedReader.PAGE_SIZE) { releaseNode("v0.0.${100 - it}") }
            first = releasesResponse(*page.toTypedArray(), next = "next")
            rest = releasesResponse(releaseNode("v0.0.1"))
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            viewModel.perform(ReleasesAction.ReadMore)
            advanceUntilIdle()

            assertEquals(
                "v0.0.1",
                viewModel.state.value.others
                    .last()
                    .ref.tag,
            )
            assertNull(
                viewModel.state.value.releases
                    ?.nextPage,
            )
        }

    @Test
    fun savesFile() =
        runTest {
            downloads.states[0] = DownloadState.Running(1, total = 2)
            val viewModel = viewModel()
            viewModel.refresh(byUser = false)
            advanceUntilIdle()
            val file =
                viewModel.state.value.latest!!
                    .files
                    .first()
                    .file
            viewModel.perform(ReleasesAction.Download(file))
            testScheduler.advanceTimeBy(1_000)

            assertEquals(listOf("https://blob.example.com/octavo.apk" to "octavo.apk"), downloads.started)
            assertEquals(mapOf(file.key to downloads.states[0]), viewModel.state.value.downloads)
            viewModel.perform(ReleasesAction.CancelDownload(file))
            advanceUntilIdle()
            assertEquals(emptyMap(), viewModel.state.value.downloads)
        }

    /** 名前がタグの繰り返しなら、変更点の初めの文を見せる */
    @Test
    fun summarizesChanges() {
        val generated =
            "<h2>What's Changed</h2><ul><li>会話を続ける by <a href=\"https://github.com/toga4\">@toga4</a> in " +
                "<a href=\"https://github.com/toga4/octavo/pull/95\">#95</a></li><li>次</li></ul>"

        assertEquals("会話を続ける", summaryOf("v0.1.195", "0.1.195", generated))
        assertEquals("安全性を直す", summaryOf("v2.108.0", "CLI 2.108.0", "<h2>Security</h2><p>安全性を直す</p>"))
        assertEquals("Issue の画面を試す", summaryOf("v0.2.0-beta.1", "Issue の画面を試す", generated))
        assertEquals("", summaryOf("v1", "", ""))
        // タグを選んでいない下書き
        assertEquals("次の版", summaryOf("", "次の版", ""))
    }

    private suspend fun TestScope.viewModel(): ReleasesViewModel {
        val (gitHub, _) =
            fakeRestGitHub { request, body ->
                val path = request.url.encodedPath
                when {
                    path.endsWith("/assets") -> {
                        respond(ASSETS)
                    }

                    "/assets/" in path -> {
                        val location = headersOf(HttpHeaders.Location, "https://blob.example.com/octavo.apk")
                        respond("", HttpStatusCode.Found, location)
                    }

                    "latestRelease" in body -> {
                        respond(latest)
                    }

                    else -> {
                        respond(if ("\"after\":null" in body) first else rest)
                    }
                }
            }
        val downloader = FileDownloader(gitHub, downloads, this)
        return ReleasesViewModel(repository, ReleasesApi(gitHub), ReleaseApi(gitHub), downloader)
    }
}
