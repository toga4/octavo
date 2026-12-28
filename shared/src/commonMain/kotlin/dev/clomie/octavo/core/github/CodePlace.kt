package dev.clomie.octavo.core.github

import io.ktor.http.encodeURLPath
import kotlinx.serialization.Serializable

/** リポジトリの中の、ファイルかフォルダーの場所 */
@Serializable
data class CodePlace(
    val repository: RepositoryRef,
    /** ブランチ・タグ・コミットの名前。null なら、既定のブランチ */
    val revision: String? = null,
    /** 前後に `/` の無いパス。リポジトリの根では空にする */
    val path: String = "",
) {
    val name: String get() = path.substringAfterLast('/')

    /** この場所を含むフォルダーのパス */
    val folder: String get() = path.substringBeforeLast('/', "")

    fun at(path: String) = copy(path = path)

    /** GitHub の Web での URL。[lines] があれば、その行を指す */
    fun url(
        lines: LineRange? = null,
        isFolder: Boolean = false,
    ): String = urlOf(if (isFolder) "tree" else "blob") + lines?.let { "#$it" }.orEmpty()

    /** 文書の中の見出し [id] を指す URL */
    fun headingUrl(id: String): String = "${url()}#${id.encodeURLPath()}"

    /** 行ごとの、最後に変えたコミットを見る URL。[lines] があれば、その行を指す */
    fun blameUrl(lines: LineRange? = null): String = urlOf("blame") + lines?.let { "#$it" }.orEmpty()

    /** この場所を変えたコミットの一覧の URL */
    val historyUrl: String get() = urlOf("commits")

    /** ファイルの中身の URL。画像を見せるために使う */
    val rawUrl: String get() = urlOf("raw")

    private fun urlOf(kind: String) =
        "https://github.com/$repository/$kind/${"${revision ?: "HEAD"}/$path".removeSuffix("/").encodeURLPath()}"
}

/** ファイルの中の続いた行。1 から数え、[last] も含む */
@Serializable
data class LineRange(
    val first: Int,
    val last: Int = first,
) {
    operator fun contains(line: Int) = line in first..last

    /** GitHub の URL の `#` の後ろに書く形 */
    override fun toString() = if (first == last) "L$first" else "L$first-L$last"
}
