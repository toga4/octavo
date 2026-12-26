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
import dev.clomie.octavo.core.github.decodeUrl
import dev.clomie.octavo.core.github.fileBytes
import dev.clomie.octavo.core.github.optional
import okio.Buffer
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString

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
        return Fetcher { fetch(place, options) }
    }

    /**
     * 読めなければ null を返し、URL をそのまま読む部品に任せる。
     *
     * `/` を含む名前のブランチを指す URL からは、画像の場所が分からない。
     * Git LFS に置いた画像は、API からは、置き場所を書いた文だけが返る。
     */
    private suspend fun fetch(
        place: CodePlace,
        options: Options,
    ): FetchResult? {
        val bytes = optional { gitHub.fileBytes(place) }?.toByteString() ?: return null
        if (bytes.startsWith(LfsPointer)) return null
        val source = ImageSource(Buffer().write(bytes), options.fileSystem)
        return SourceFetchResult(source, mimeType = null, DataSource.NETWORK)
    }

    companion object {
        private val LfsPointer = "version https://git-lfs.github.com/spec/".encodeUtf8()
        private val ImageUrl =
            Regex(
                """https://github\.com/([\w-]+)/([\w.-]+)/(?:raw/([^?#]+)(?:\?[^#]*)?|blob/([^?#]+)\?raw=(?:true|1))""",
            )

        /** [url] がリポジトリの中のファイルを指していれば、その場所 */
        internal fun placeOf(url: String): CodePlace? {
            val (owner, name, raw, blob) = ImageUrl.matchEntire(url)?.destructured ?: return null
            val place = (raw + blob).decodeUrl() ?: return null
            val path = place.substringAfter('/', "").ifEmpty { return null }
            return CodePlace(RepositoryRef(owner, name), place.substringBefore('/'), path)
        }
    }
}

/** アプリが画像として見せるファイルかどうか */
fun isImagePath(path: String): Boolean = path.substringAfterLast('.', "").lowercase() in ImageExtensions

private val ImageExtensions = setOf("png", "jpg", "jpeg", "gif", "webp", "svg", "bmp", "avif")
