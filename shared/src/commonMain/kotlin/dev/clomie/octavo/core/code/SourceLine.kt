package dev.clomie.octavo.core.code

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.diff.Syntax
import dev.clomie.octavo.core.diff.SyntaxSpan
import dev.clomie.octavo.core.diff.color
import dev.clomie.octavo.core.diff.expandTabs
import dev.clomie.octavo.core.diff.tabRuns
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
    fun shownText(): String = if (isTruncated) text.takeWhole(MAX_SHOWN) + "…" else text

    /** [shownText] が、長い行を切って「…」を付けている */
    val isTruncated get() = text.length > MAX_SHOWN

    /**
     * 画面に見せる文字に、色と、元のコードの文字に戻すための印 ([toSourceText]) を付ける。
     *
     * [columns] は折り返す文字数で、折り返さなければ null にする。[emphasis] は、[emphasisColor] で塗る範囲である。
     */
    fun toAnnotatedString(
        columns: Int?,
        colors: OctavoColors,
        emphasis: List<IntRange> = emptyList(),
        emphasisColor: Color = Color.Unspecified,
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
            emphasis.forEach { range ->
                wrapped.ranges(range.first, range.last + 1).forEach {
                    addStyle(SpanStyle(background = emphasisColor), it.first, it.last + 1)
                }
            }
            syntax.forEach { span ->
                wrapped.ranges(span.start, span.end).forEach {
                    addStyle(SpanStyle(color = span.kind.color(colors)), it.first, it.last + 1)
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
