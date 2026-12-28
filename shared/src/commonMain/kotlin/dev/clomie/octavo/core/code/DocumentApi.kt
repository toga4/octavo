package dev.clomie.octavo.core.code

import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.file
import dev.clomie.octavo.core.github.optional
import dev.clomie.octavo.core.markdown.DocumentSource
import dev.clomie.octavo.core.markdown.MarkdownBlock
import dev.clomie.octavo.core.markdown.readMarkdown
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Markdown などで書いたファイルを、GitHub の Web と同じように整えたもの */
class Document(
    val path: String,
    /** GitHub の Web での URL */
    val url: String,
    val blocks: List<MarkdownBlock>,
)

class DocumentApi(
    private val gitHub: GitHubClient,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) {
    /** [commit] の時点の、[place] の文書 */
    suspend fun read(
        place: CodePlace,
        commit: String,
    ): Document = read(gitHub.file(place.copy(revision = commit), GitHubClient.HTML), place, commit)

    /** リポジトリの説明。[root] は、リポジトリの根の場所である。GitHub が見つけなければ null を返す */
    suspend fun readme(
        root: CodePlace,
        commit: String,
    ): Document? {
        val path = listOf("repos", root.repository.owner, root.repository.name, "readme")
        val html =
            optional { gitHub.read(path, mapOf("ref" to commit), GitHubClient.HTML).decodeToString() } ?: return null
        // 根のほか、`.github` か `docs` のフォルダーに置いてあることがある
        return read(html, root.at(DataPath.find(html)?.groupValues?.get(1) ?: "README.md"), commit)
    }

    private suspend fun read(
        html: String,
        place: CodePlace,
        commit: String,
    ): Document {
        val blocks =
            withContext(computation) {
                readMarkdown(html, expandsReferences = false, DocumentSource(place, commit))
            }
        return Document(place.path, place.url(), blocks)
    }

    companion object {
        private val DataPath = Regex("""data-path="([^"]*)"""")
        private val Extensions =
            setOf("md", "markdown", "mkd", "mkdn", "mdown", "rst", "adoc", "asciidoc", "org", "textile")

        /** GitHub が HTML に整える種類のファイルかどうか */
        fun canRead(path: String): Boolean = path.substringAfterLast('.', "").lowercase() in Extensions
    }
}
