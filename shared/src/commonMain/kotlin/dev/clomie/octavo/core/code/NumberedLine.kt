package dev.clomie.octavo.core.code

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.HorizontalOffset
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.SidewaysBox
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.find.FindScroll
import dev.clomie.octavo.core.find.revealShown

/** 続いて並ぶ行に共通する見せ方。幅 [width] に、行番号が [maxNumber] まで、長さが半角 [maxColumns] 文字までの行を並べる */
class CodeLayout(
    val metrics: CodeMetrics,
    maxNumber: Int,
    maxColumns: Int,
    width: Dp,
    /** 横に送った量。折り返すときは null */
    val offset: HorizontalOffset?,
    /** 画面の中の検索で見つけた所まで送る。検索が無ければ null */
    val findScroll: FindScroll? = null,
    /** 行の文字を選んでいる */
    val isSelectingText: () -> Boolean = { false },
) {
    /** 行番号の列の幅 */
    val gutterWidth: Dp = metrics.gutterWidth(maxNumber)

    /** いちばん長い行の幅 (px) */
    val contentWidth: Float = (maxColumns + 1) * metrics.charWidth

    /** 折り返す文字数。横に送るときは null */
    val columns: Int? = if (offset == null) metrics.columnsIn(width - gutterWidth - END_SPACE) else null

    private companion object {
        val END_SPACE = 4.dp
    }
}

/** 行番号とコードの 1 行。選んだ行は、行番号まで黄色く塗る */
@Composable
fun NumberedLine(
    number: String,
    text: AnnotatedString,
    layout: CodeLayout,
    isSelected: Boolean,
    /** 行を押したとき。行を選べなければ null */
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    numberColor: Color = OctavoTheme.colors.subtle,
    background: Color = OctavoTheme.colors.background,
    /** コードの名前を押したとき。名前を押せなければ null */
    onClickName: ((String) -> Unit)? = null,
    /** コードの右に置く印 */
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = OctavoTheme.colors
    val style = layout.metrics.style
    val offset = layout.offset
    var lastLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val reveal = layout.findScroll?.let { Modifier.revealShown(text, { lastLayout }, it, offset) } ?: Modifier
    Row(
        modifier
            .fillMaxWidth()
            .then(reveal)
            .background(if (isSelected) colors.markBackground else background)
            .drawBehind {
                if (isSelected) drawRect(colors.mark, size = Size(layout.gutterWidth.toPx(), size.height))
            }.then(onClick?.let { Modifier.tapLine("Select line", layout.isSelectingText, it) } ?: Modifier)
            .semantics { selected = isSelected },
    ) {
        DisableSelection {
            Text(
                number,
                style = style,
                color = if (isSelected) colors.onMark else numberColor,
                textAlign = TextAlign.End,
                softWrap = false,
                maxLines = 1,
                modifier = Modifier.width(layout.gutterWidth).padding(end = 4.dp),
            )
        }
        val tap = onClickName?.let { Modifier.tapName({ lastLayout }, layout.isSelectingText, it) } ?: Modifier
        if (offset == null) {
            Text(text, Modifier.weight(1f), tap, style, colors.text, onTextLayout = { lastLayout = it })
        } else {
            SidewaysBox(offset, Modifier.weight(1f), layout.contentWidth) {
                Text(
                    text,
                    textModifier = tap,
                    style = style,
                    color = colors.text,
                    softWrap = false,
                    maxLines = 1,
                    onTextLayout = { lastLayout = it },
                )
            }
        }
        trailing()
    }
}
