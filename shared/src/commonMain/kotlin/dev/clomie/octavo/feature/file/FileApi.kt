package dev.clomie.octavo.feature.file

import dev.clomie.octavo.core.code.DocumentApi
import dev.clomie.octavo.core.code.FoundCode
import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.code.columns
import dev.clomie.octavo.core.code.findCode
import dev.clomie.octavo.core.code.isImagePath
import dev.clomie.octavo.core.diff.Syntax
import dev.clomie.octavo.core.find.Hit
import dev.clomie.octavo.core.find.occurrencesOf
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.fileBytes
import dev.clomie.octavo.core.github.toLines
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** 開いたファイル */
class OpenedFile(
    val place: CodePlace,
    /** 中身を読んだコミット */
    val commit: String,
    /** [place] の版がタグだった */
    val isTag: Boolean,
    val bytes: Long,
    /** 文として読めなければ null */
    val code: SourceCode?,
    /** [place] の版がブランチで、利用者がコミットできる */
    val canCommit: Boolean = false,
    /** [place] の版が、リポジトリの既定のブランチである */
    val isDefaultBranch: Boolean = false,
) {
    /** 画像なら、その URL */
    val imageUrl: String? = if (isImagePath(place.path)) place.copy(revision = commit).rawUrl else null

    /** Markdown のように、整えて見せられる文書 */
    val isDocument: Boolean get() = code != null && DocumentApi.canRead(place.path)
}

class SourceCode(
    val lines: List<SourceLine>,
    /** 名前を押して、定義と参照元を探せる */
    val hasDefinitions: Boolean = false,
) {
    /** いちばん長い行の、半角の文字数 */
    val maxColumns: Int = lines.maxOfOrNull { it.shownText().columns() } ?: 0

    /** [range] の行の、元のコード */
    fun sourceOf(range: LineRange): String =
        lines.filterIndexed { index, _ -> index + 1 in range }.joinToString("\n") { it.source }

    /** [word] と書いてある所。場所は、1 から数えた行の番号である */
    fun search(word: String): List<Hit<Int>> =
        lines.flatMapIndexed { index, line -> line.findableText.occurrencesOf(word).map { Hit(index + 1, it) } }
}

class FileApi(
    private val gitHub: GitHubClient,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) {
    /** 最後に開いたファイル。同じファイルの別の行へ移るときに、読み直さない */
    private var last: OpenedFile? = null

    /**
     * [place] のファイルを開く。[commit] があれば、その時点のものを読む。
     *
     * ファイルでなくフォルダーだったら、[OpenedFile] の代わりに、その場所を返す。
     */
    suspend fun open(
        place: CodePlace,
        commit: String?,
    ): Opened {
        last?.takeIf { it.place == place && it.commit == commit }?.let { return Opened.File(it) }
        val found =
            gitHub.findCode<BlobNode>(place, BLOB, commit)
                ?: throw GitHubException.Refused("No commits yet")
        val bytes = found.content.byteSize ?: return Opened.Folder(found.place)
        val text = textOf(found)
        val code =
            text?.let {
                withContext(computation) { readCode(found.place.path, it) }
            }
        val file =
            OpenedFile(
                found.place,
                found.commit,
                found.isTag,
                bytes,
                code,
                found.canCommit,
                isDefaultBranch = found.place.revision == found.defaultBranch,
            )
        last = file
        return Opened.File(file)
    }

    private fun readCode(
        path: String,
        text: String,
    ) = SourceCode(SourceLine.readAll(path, text.toLines()), Syntax.of(path)?.hasDefinitions == true)

    /** ファイルの文。文でないか、画面に並べるには大きすぎれば null を返す */
    private suspend fun textOf(found: FoundCode<BlobNode>): String? {
        val blob = found.content
        if (blob.text == null || !blob.isTruncated) return blob.text
        if (blob.byteSize == null || blob.byteSize > MAX_BYTES) return null
        // GraphQL は、長い文を途中で切って返す
        return gitHub.fileBytes(found.place.copy(revision = found.commit)).decodeToString()
    }

    private companion object {
        const val BLOB = "... on Blob { byteSize isTruncated text }"

        /** 色を付けて並べても、端末が待たせずに開ける大きさ */
        const val MAX_BYTES = 2_000_000
    }
}

/** 場所を開いた結果 */
sealed interface Opened {
    class File(
        val file: OpenedFile,
    ) : Opened

    class Folder(
        val place: CodePlace,
    ) : Opened
}

@Serializable
private class BlobNode(
    /** ファイルでなければ null */
    val byteSize: Long? = null,
    val isTruncated: Boolean = false,
    /** バイナリなら null */
    val text: String? = null,
)
