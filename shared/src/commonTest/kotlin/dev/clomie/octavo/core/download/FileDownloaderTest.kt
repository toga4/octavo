package dev.clomie.octavo.core.download

import dev.clomie.octavo.FakePlatform
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.platform.DownloadState
import dev.clomie.octavo.fakeSession
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class FileDownloaderTest {
    private var location: String? = null
    private val accepted = mutableListOf<String?>()
    private val platform =
        FakePlatform(token = "token-1") { request ->
            accepted += request.headers[HttpHeaders.Accept]
            val target = location
            if (target == null) {
                status(HttpStatusCode.Gone, "Artifact has expired")
            } else {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, target))
            }
        }

    @Test
    fun savesWithNameOfRedirectTarget() =
        runTest {
            suspend fun nameFor(disposition: String): String {
                location = "$BLOB?$disposition&sig=a%2Fb%3D"
                val _ = download()
                val (url, name) = platform.downloadService.started.last()
                // 署名が合わなくなるため、URL を書き換えない
                assertEquals(location, url)
                return name
            }

            assertEquals("a.apk", nameFor("rscd=attachment%3B+filename%3D%22a.apk%22"))
            assertEquals("mapping.txt", nameFor("rscd=attachment%3B%20filename%3Dmapping.txt"))
            assertEquals("画面 1.zip", nameFor("rscd=attachment%3B+filename%3D%22%E7%94%BB%E9%9D%A2%201.zip%22"))
            assertEquals("a;b.zip", nameFor("rscd=attachment%3B+filename%3D%22a%3Bb.zip%22"))
            assertEquals("evil.sh", nameFor("rscd=attachment%3B+filename%3D%22..%2F..%2Fevil.sh%22"))
            assertEquals("screens.zip", nameFor("rscd=attachment%3B+filename%3D%22..%22"))
            assertEquals("screens.zip", nameFor("sp=r"))
        }

    @Test
    fun asksForGivenFormat() =
        runTest {
            location = BLOB

            val _ = download(accept = "application/octet-stream")

            assertEquals(listOf<String?>("application/octet-stream"), accepted)
        }

    @Test
    fun failsWithReasonOfGitHub() =
        runTest {
            val error = assertFailsWith<GitHubException> { download() }

            assertEquals("Artifact has expired", error.message)
            assertEquals(emptyList(), platform.downloadService.started)
        }

    /** 保存が終わるまで進み具合を読み、途中でもう一度押しても重ねない */
    @Test
    fun followsProgress() =
        runTest {
            location = BLOB
            val service = platform.downloadService
            service.states[0] = DownloadState.Running(30, total = 100)
            val downloader = download()
            advanceTimeBy(1.seconds)
            assertEquals(DownloadState.Running(30, total = 100), downloader.states.value["screens"])

            downloader.download(FILE)
            assertEquals(1, service.started.size)
            service.states[0] = DownloadState.Failed
            advanceUntilIdle()

            assertEquals(mapOf("screens" to DownloadState.Failed), downloader.states.value)
            downloader.download(FILE)
            advanceUntilIdle()
            assertEquals(mapOf("screens" to DownloadState.Saved), downloader.states.value)
        }

    /** 端末が保存を始められなければ、進み具合を消し、もう一度押せるようにする */
    @Test
    fun allowsRetryWhenDeviceRefuses() =
        runTest {
            location = BLOB
            platform.downloadService.isBroken = true
            val session = fakeSession(platform.tokenStore)
            session.restore()
            val downloader = FileDownloader(GitHubClient(platform.httpEngine, session), platform.downloadService, this)

            val _ = assertFailsWith<IOException> { downloader.download(FILE) }
            assertEquals(emptyMap(), downloader.states.value)

            platform.downloadService.isBroken = false
            downloader.download(FILE)
            advanceUntilIdle()
            assertEquals(mapOf("screens" to DownloadState.Saved), downloader.states.value)
        }

    @Test
    fun forgetsCancelledFile() =
        runTest {
            location = BLOB
            val service = platform.downloadService
            service.states[0] = DownloadState.Running(0, total = null)
            val downloader = download()

            downloader.cancel("screens")
            advanceUntilIdle()

            assertEquals(emptyMap(), downloader.states.value)
            assertNull(service.stateOf(0))
        }

    private suspend fun TestScope.download(accept: String = GitHubClient.JSON): FileDownloader {
        val session = fakeSession(platform.tokenStore)
        session.restore()
        val downloader = FileDownloader(GitHubClient(platform.httpEngine, session), platform.downloadService, this)
        downloader.download(FILE.copy(accept = accept))
        return downloader
    }

    private companion object {
        val FILE = RemoteFile("screens", listOf("artifacts", "1", "zip"), "screens.zip")
        const val BLOB = "https://blob.example.com/file"
    }
}
