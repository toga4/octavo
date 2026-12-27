package dev.clomie.octavo.core.code

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import dev.clomie.octavo.core.design.SyntaxColors
import dev.clomie.octavo.core.diff.Syntax
import dev.clomie.octavo.core.diff.SyntaxSpan
import dev.clomie.octavo.core.diff.color
import dev.clomie.octavo.core.diff.endOfWord
import dev.clomie.octavo.core.diff.expandTabs
import dev.clomie.octavo.core.diff.isWordStart
import dev.clomie.octavo.core.diff.tabRuns
import dev.clomie.octavo.core.find.Highlight
import dev.clomie.octavo.core.find.addHighlight
import dev.clomie.octavo.core.text.takeWhole

/** コードの 1 行。[text] は [source] のタブを空白に直したもので、[syntax] は [text] の位置を指す */
data class SourceLine(
    val source: String,
    val text: String,
    val syntax: List<SyntaxSpan>,
) {
    /**
     * 画面に見せる文字。
     *
     * 1 行に全部を書いた生成物などで描画が止まらないように、長い行は [MAX_SHOWN] 文字で切って「…」を付ける。
     */
    fun shownText(): String = if (isTruncated) findableText + "…" else text

    /** [text] のうち、画面に見せる分。画面の中の検索は、見えている文字だけを探す */
    val findableText: String get() = if (isTruncated) text.takeWhole(MAX_SHOWN) else text

    /** [shownText] が、長い行を切って「…」を付けている */
    val isTruncated get() = text.length > MAX_SHOWN

    /** コメントと文字列の外にある、キーワードでない名前の範囲。文字列でも、`$名前` のように埋め込んだものは含む */
    fun names(): List<IntRange> =
        buildList {
            var index = 0
            while (index < text.length) {
                if (!text[index].isLetterOrDigit() && text[index] != '_') {
                    index++
                    continue
                }
                val end = text.endOfWord(index)
                if (text[index].isWordStart() && isName(index)) add(index until end)
                index = end
            }
        }

    /** [name] と書いてある、[names] の範囲 */
    fun occurrences(name: String): List<IntRange> =
        if (name in text) names().filter { text.substring(it) == name } else emptyList()

    private fun isName(start: Int): Boolean =
        when (syntax.find { start in it.start until it.end }?.kind) {
            SyntaxSpan.Kind.Keyword, SyntaxSpan.Kind.Number, SyntaxSpan.Kind.Comment -> false
            SyntaxSpan.Kind.String -> isEmbedded(start)
            else -> true
        }

    private fun isEmbedded(start: Int): Boolean {
        val before = text.substring(0, start)
        return before.endsWith('$') || before.lastIndexOf("\${") > before.lastIndexOf('}')
    }

    /**
     * 画面に見せる文字に、色と、元のコードの文字に戻すための印 ([toSourceText]) を付ける。
     *
     * [columns] は折り返す文字数で、折り返さなければ null にする。[highlights] は、後ろのものを上に塗る。
     * [marksNames] なら、押した所の名前が分かるように ([nameAt])、名前に印を付ける。
     */
    fun toAnnotatedString(
        columns: Int?,
        colors: SyntaxColors,
        highlights: List<Highlight> = emptyList(),
        marksNames: Boolean = false,
    ): AnnotatedString {
        val shown = shownText()
        val wrapped = if (columns == null) WrappedText(shown, emptyList(), 0) else wrapLine(shown, columns)
        return buildAnnotatedString {
            append(wrapped.text)
            wrapped.inserted.forEach(::markSkipped)
            // 切った行の「…」は、元のコードに無い
            if (isTruncated) wrapped.ranges(shown.length - 1, shown.length).forEach(::markSkipped)
            val body = if (isTruncated) shown.length - 1 else shown.length
            source.tabRuns().forEachIndexed { index, run ->
                wrapped.ranges(run.first, minOf(run.last + 1, body)).filterNot { it.isEmpty() }.forEach {
                    markTab(it, index)
                }
            }
            if (marksNames) {
                names().filter { it.last < body }.forEach { range ->
                    wrapped.ranges(range.first, range.last + 1).forEach { markName(it, text.substring(range)) }
                }
            }
            syntax.forEach { span ->
                wrapped.ranges(span.start, span.end).forEach {
                    addStyle(SpanStyle(color = span.kind.color(colors)), it.first, it.last + 1)
                }
            }
            highlights.forEach { highlight ->
                // 長い行を切った先にある文字は、画面に無い
                val range = highlight.range.first..minOf(highlight.range.last, body - 1)
                if (!range.isEmpty()) {
                    wrapped.ranges(range.first, range.last + 1).forEach { addHighlight(highlight, it) }
                }
            }
        }
    }

    companion object {
        private const val MAX_SHOWN = 3000

        /** [path] のファイルの、続いた行を読む */
        fun readAll(
            path: String,
            lines: List<String>,
        ): List<SourceLine> {
            val texts = lines.map { it.expandTabs() }
            val syntax = Syntax.of(path)?.highlight(texts)
            return lines.mapIndexed { index, line ->
                SourceLine(line, texts[index], syntax?.get(index).orEmpty())
            }
        }
    }
}
