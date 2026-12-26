package dev.clomie.octavo.core.code

import coil3.ImageLoader
import coil3.Uri
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryRef
import io.ktor.http.decodeURLPart
import okio.Buffer

/**
 * リポジトリの中の画像を、GitHub の API で読む。
 *
 * private のリポジトリの画像は、ログインしていないと読めない。
 * 画像の URL は GitHub の別のホストへ転送されるため、そこにトークンを送らずに、API から中身を受け取る。
 */
class RepositoryImages(
    private val gitHub: GitHubClient,
) : Fetcher.Factory<Uri> {
    override fun create(
        data: Uri,
        options: Options,
        imageLoader: ImageLoader,
    ): Fetcher? {
        val place = placeOf(data.toString()) ?: return null
        return object : Fetcher {
            override suspend fun fetch(): FetchResult =
                SourceFetchResult(
                    ImageSource(Buffer().write(gitHub.fileBytes(place)), options.fileSystem),
                    mimeType = null,
                    DataSource.NETWORK,
                )
        }
    }

    companion object {
        private val ImageUrl =
            Regex(
                """https://github\.com/([\w-]+)/([\w.-]+)/(?:raw/([^/?#]+)/([^?#]+)|blob/([^/?#]+)/([^?#]+)\?raw=(?:true|1))""",
            )

        /** [url] がリポジトリの中のファイルを指していれば、その場所 */
        internal fun placeOf(url: String): CodePlace? {
            val (owner, name, raw, rawPath, blob, blobPath) = ImageUrl.matchEntire(url)?.destructured ?: return null
            val path = (rawPath + blobPath).decodeURLPart()
            return CodePlace(RepositoryRef(owner, name), (raw + blob).decodeURLPart(), path)
        }
    }
}
