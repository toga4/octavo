package dev.clomie.octavo.core.download

import dev.clomie.octavo.FakePlatform
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.status
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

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
                download()
                val (url, name) = platform.downloaded.last()
                // 署名が合わなくなるため、URL を書き換えない
                assertEquals(location, url)
                return name
            }

            assertEquals("a.apk", nameFor("rscd=attachment%3B+filename%3D%22a.apk%22"))
            assertEquals("mapping.txt", nameFor("rscd=attachment%3B%20filename%3Dmapping.txt"))
            assertEquals("画面 1.zip", nameFor("rscd=attachment%3B+filename%3D%22%E7%94%BB%E9%9D%A2%201.zip%22"))
            assertEquals("evil.sh", nameFor("rscd=attachment%3B+filename%3D%22..%2F..%2Fevil.sh%22"))
            assertEquals("screens.zip", nameFor("rscd=attachment%3B+filename%3D%22..%22"))
            assertEquals("screens.zip", nameFor("sp=r"))
        }

    @Test
    fun asksForGivenFormat() =
        runTest {
            location = BLOB

            download(accept = "application/octet-stream")

            assertEquals(listOf<String?>("application/octet-stream"), accepted)
        }

    @Test
    fun failsWithReasonOfGitHub() =
        runTest {
            val error = assertFailsWith<GitHubException> { download() }

            assertEquals("Artifact has expired", error.message)
            assertEquals(emptyList(), platform.downloaded)
        }

    private suspend fun download(accept: String = GitHubClient.JSON) {
        val session = Session(platform.tokenStore)
        session.restore()
        FileDownloader(GitHubClient(platform.httpEngine, session), platform)
            .download(listOf("artifacts", "1", "zip"), "screens.zip", accept)
    }

    private companion object {
        const val BLOB = "https://blob.example.com/file"
    }
}
