package dev.clomie.octavo.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.code.CodeHit
import dev.clomie.octavo.core.code.PathText
import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.code.expandedLength
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerOnFirstLine
import dev.clomie.octavo.core.find.Highlight
import dev.clomie.octavo.core.github.FoundPage
import dev.clomie.octavo.core.github.GitHubClient
import dev.clomie.octavo.core.github.RepositoryNameNode
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.RestSearchTarget
import dev.clomie.octavo.core.github.searchRest
import dev.clomie.octavo.core.github.toLines
import dev.clomie.octavo.core.listing.FoundRoute
import dev.clomie.octavo.core.listing.FoundSource
import dev.clomie.octavo.core.listing.FoundViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 検索で見つけたファイル */
data class FoundFile(
    val repository: RepositoryRef,
    val path: String,
    /** GitHub が探したコミット。[snippets] は、このコミットの中身である */
    val commit: String?,
    /** ファイルの名前だけで見つけたときは空 */
    val snippets: List<Snippet>,
)

/** ファイルの中で見つけた所と、その前後の行 */
data class Snippet(
    /** 押したときに開く、初めに見つけた所 */
    val hit: CodeHit,
    val lines: List<SourceLine>,
    /** [lines] ごとの、見つけた文字の位置 */
    val matches: List<List<IntRange>>,
)

/** 検索で見つけたコード */
class FoundCode(
    private val gitHub: GitHubClient,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) : FoundSource<FoundFile, Nothing> {
    override suspend fun find(
        query: String,
        after: String?,
    ): FoundPage<FoundFile> {
        val found = gitHub.searchRest<FoundFileNode>(RestSearchTarget.Code, query, after, hasMatches = true)
        return withContext(computation) { found.map { it.toFile() } }
    }

    override fun idOf(item: FoundFile) = "${item.repository}/${item.path}"
}

@Composable
fun FoundCodeRoute(
    viewModel: FoundViewModel<FoundFile, Nothing>,
    query: String,
    /** 1 つのリポジトリの中を探していれば、その名前を省く */
    hidesRepository: Boolean,
    onOpen: (FoundFile, CodeHit?) -> Unit,
    modifier: Modifier = Modifier,
) = FoundRoute(viewModel, query, noun = "files", Glyph.File, modifier) { file, _ ->
    FoundFileRow(file, hidesRepository, onOpen = { onOpen(file, it) })
}

/** ファイルの場所と、見つけた所。押した所を開く */
@Composable
internal fun FoundFileRow(
    file: FoundFile,
    hidesRepository: Boolean,
    onOpen: (CodeHit?) -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth().padding(bottom = if (file.snippets.isEmpty()) 0.dp else 9.dp)) {
    val type = OctavoTheme.type
    Row(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { onOpen(file.snippets.firstOrNull()?.hit) }
                .padding(horizontal = ScreenEdge, vertical = 8.dp),
    ) {
        val icon = Modifier.centerOnFirstLine(if (hidesRepository) type.body else type.meta, 15.dp)
        GlyphIcon(Glyph.File, null, icon, size = 15.dp, tint = OctavoTheme.colors.subtle)
        Column(Modifier.weight(1f)) {
            if (!hidesRepository) {
                Text(
                    "${file.repository}",
                    style = type.meta,
                    color = OctavoTheme.colors.subtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PathText(file.path, type.body)
        }
    }
    Column(Modifier.padding(horizontal = ScreenEdge), Arrangement.spacedBy(6.dp)) {
        file.snippets.forEach { snippet -> SnippetText(snippet, onClick = { onOpen(snippet.hit) }) }
    }
}

@Composable
private fun SnippetText(
    snippet: Snippet,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Text(
        remember(snippet, colors) { snippet.toAnnotatedString(colors) },
        style = OctavoTheme.type.code(11.sp),
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(colors.surface)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 9.dp, vertical = 6.dp),
    )
}

/** すべての行にある字下げを除いた文字 */
private fun Snippet.toAnnotatedString(colors: OctavoColors): AnnotatedString {
    val indent = lines.filter { it.text.isNotBlank() }.minOfOrNull { line -> line.text.indexOfFirst { it != ' ' } } ?: 0
    return buildAnnotatedString {
        lines.forEachIndexed { index, line ->
            if (index > 0) append('\n')
            val marks = matches[index].map { Highlight(it, colors.nameBackground) }
            val text = line.toAnnotatedString(columns = null, colors.syntax, marks)
            append(text.subSequence(minOf(indent, text.length), text.length))
        }
    }
}

@Serializable
private class FoundFileNode(
    private val path: String,
    /** 探したコミットを `ref` に含む */
    private val url: String,
    private val repository: RepositoryNameNode,
    @SerialName("text_matches") private val textMatches: List<TextMatchNode> = emptyList(),
) {
    fun toFile() =
        FoundFile(
            repository.toRef(),
            path,
            url.substringAfter("ref=", "").substringBefore('&').ifEmpty { null },
            textMatches.mapNotNull { it.toSnippet(path) },
        )
}

@Serializable
private class TextMatchNode(
    private val fragment: String,
    /** 見つけた所。ファイルの中身は `content`、パスは `path` */
    private val property: String,
    private val matches: List<MatchNode>,
) {
    fun toSnippet(path: String): Snippet? {
        if (property != "content") return null
        val bytes = fragment.encodeToByteArray()
        val found = matches.mapNotNull { it.rangeIn(fragment, bytes) }.sortedBy { it.first }
        val first = found.firstOrNull() ?: return null
        val sources = fragment.toLines()
        var start = 0
        val ranges =
            sources.map { source ->
                val line = start until start + source.length
                // 前の行の終わりにある改行と、`\r` を数える
                start = (fragment.indexOf('\n', line.last + 1) + 1).takeIf { it > 0 } ?: fragment.length
                found.mapNotNull { it.within(line) }.map { it.expandedIn(source) }
            }
        return Snippet(CodeHit(fragment, first.first, first.last + 1), SourceLine.readAll(path, sources), ranges)
    }
}

/** この範囲のうち、[line] にある分を、行の中の位置で返す */
private fun IntRange.within(line: IntRange): IntRange? {
    val shared = maxOf(first, line.first)..minOf(last, line.last)
    return if (shared.isEmpty()) null else shared.first - line.first..shared.last - line.first
}

/** 画面に見せる文字は、[source] のタブを空白に広げている */
private fun IntRange.expandedIn(source: String): IntRange =
    source.expandedLength(first)..<source.expandedLength(last + 1)

@Serializable
private class MatchNode(
    private val text: String,
    private val indices: List<Int>,
) {
    /** コードの検索は、位置を UTF-8 のバイト数で返す。[bytes] は [fragment] のバイト列である */
    fun rangeIn(
        fragment: String,
        bytes: ByteArray,
    ): IntRange? {
        val counted = indices.firstOrNull()?.takeIf { it in 0..bytes.size }?.let { bytes.decodeToString(0, it).length }
        val start = counted?.takeIf { fragment.startsWith(text, it) } ?: fragment.indexOf(text)
        return if (start < 0 || text.isEmpty()) null else start until start + text.length
    }
}
