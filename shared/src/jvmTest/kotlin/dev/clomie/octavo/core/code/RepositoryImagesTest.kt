package dev.clomie.octavo.core.code

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.annotation.ExperimentalCoilApi
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.FullImage
import dev.clomie.octavo.core.markdown.imageRequest
import dev.clomie.octavo.fakeRestGitHub
import dev.clomie.octavo.status
import dev.clomie.octavo.testDispatcher
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalCoilApi::class)
class RepositoryImagesTest {
    private val image = CodePlace(RepositoryRef("toga4", "octavo"), "c0ffee", "docs/a b.svg")

    /** API から読んだものと、URL をそのまま読んだもの */
    private val read = mutableListOf<String>()

    /** private のリポジトリの画像は、トークンの要る API から読む */
    @Test
    fun readsThroughApi() =
        runTest {
            assertIs<SuccessResult>(load(image.rawUrl, HttpStatusCode.OK, SVG))

            assertEquals(listOf("api /repos/toga4/octavo/contents/docs/a%20b.svg c0ffee"), read)
        }

    /** API から読めないか、Git LFS の置き場所しか返らなければ、URL をそのまま読む。そこにはトークンを送らない */
    @Test
    fun fallsBackToUrl() =
        runTest {
            assertIs<SuccessResult>(load(image.rawUrl, HttpStatusCode.NotFound, ""))
            assertIs<SuccessResult>(
                load(image.rawUrl, HttpStatusCode.OK, "version https://git-lfs.github.com/spec/v1\n"),
            )

            assertEquals(
                listOf(image.rawUrl, image.rawUrl).map { "web $it null" },
                read.filter { it.startsWith("web") },
            )
        }

    @Test
    fun leavesOtherImages() =
        runTest {
            assertIs<SuccessResult>(load("https://example.com/a.svg", HttpStatusCode.OK, SVG))

            assertEquals(listOf("web https://example.com/a.svg null"), read)
        }

    @Test
    fun findsPlace() {
        assertEquals(image, RepositoryImages.placeOf(image.rawUrl))
        assertEquals(image, RepositoryImages.placeOf("${image.rawUrl}?raw=true"))
        assertEquals(
            CodePlace(image.repository, "main", "a.png"),
            RepositoryImages.placeOf("https://github.com/toga4/octavo/blob/main/a.png?raw=true"),
        )
        assertNull(RepositoryImages.placeOf("https://github.com/toga4/octavo/blob/main/a.png"))
        assertNull(RepositoryImages.placeOf("https://github.com/toga4/octavo/assets/1/a.png"))
        assertNull(RepositoryImages.placeOf("https://github.com/toga4/octavo/raw/main/100%.png"))
    }

    private suspend fun load(
        url: String,
        status: HttpStatusCode,
        body: String,
    ) = imageLoader(status, body).execute(imageRequest(PlatformContext.INSTANCE, url, FullImage)).also {
        if (it is ErrorResult) it.throwable.printStackTrace()
    }

    private suspend fun imageLoader(
        status: HttpStatusCode,
        body: String,
    ): ImageLoader {
        val (gitHub, _) =
            fakeRestGitHub { request, _ ->
                read += "api ${request.url.encodedPath} ${request.url.parameters["ref"]}"
                if (status == HttpStatusCode.OK) respond(body) else status(status, "Not Found")
            }
        val (_, server) =
            fakeRestGitHub { request, _ ->
                read += "web ${request.url} ${request.headers[HttpHeaders.Authorization]}"
                respond(SVG)
            }
        return ImageLoader
            .Builder(PlatformContext.INSTANCE)
            .components {
                add(RepositoryImages(gitHub))
                add(KtorNetworkFetcherFactory(HttpClient(server)))
            }.coroutineContext(testDispatcher())
            .memoryCache(null)
            .diskCache(null)
            .build()
    }

    private companion object {
        const val SVG =
            """<svg xmlns="http://www.w3.org/2000/svg" width="8" height="8"><path d="M0 0h8v8z"/></svg>"""
    }
}
