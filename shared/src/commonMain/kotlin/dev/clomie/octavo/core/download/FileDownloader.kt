package dev.clomie.octavo.core.download

import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.platform.Platform
import io.ktor.http.Url

/** GitHub にあるファイルを、端末に保存する */
class FileDownloader(
    private val gitHub: GitHubClient,
    private val platform: Platform,
) {
    /**
     * REST API の [path] のファイルを保存する。[accept] は、ファイルを頼む形式である。
     *
     * GitHub は、別のホストの署名付きの URL へ転送する。URL は短い時間で使えなくなるため、保存する直前に調べる。
     * 転送先がファイルの名前を示さなければ、[name] の名前で保存する。
     */
    suspend fun download(
        path: List<String>,
        name: String,
        accept: String = GitHubClient.JSON,
    ) {
        val url = gitHub.locate(path, accept)
        platform.download(url, fileNameIn(url) ?: name)
    }
}

/**
 * 署名付きの [url] が示す、ファイルの名前。無ければ null を返す。
 *
 * 1 つのファイルをそのまま置いた成果物と、zip にまとめた成果物は、この名前でしか見分けられない。
 * 名前はワークフローを書いた人が決めるため、別のディレクトリを指す部分を落とす。
 */
private fun fileNameIn(url: String): String? =
    Url(url)
        .parameters["rscd"]
        ?.let { FILE_NAME.find(it) }
        ?.groupValues
        ?.get(1)
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        ?.trim()
        ?.takeUnless { it.isEmpty() || it == "." || it == ".." }

private val FILE_NAME = Regex("""filename="?([^";]+)""")
