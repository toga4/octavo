package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.material3.Text as MaterialText

/**
 * 文字を書く。アプリの中の文字は、すべてこの部品で書く。
 *
 * 書体は、文字の上に余白を多く空けるため、そのまま書くと、文字が行の中心より低くなる。
 * 行の中心に置いたアイコンとずれて見えるため、文字の中心を行の中心へ動かす。
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
) = MaterialText(
    text,
    modifier.centerText(style),
    color,
    style = style,
    textAlign = textAlign,
    maxLines = maxLines,
    overflow = overflow,
    softWrap = softWrap,
)

/** 書式を付けた文字を書く。[textModifier] は、文字と一緒に動く。文字の位置に合わせて背景を描くときに使う */
@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
    onTextLayout: (TextLayoutResult) -> Unit = {},
) = MaterialText(
    text,
    modifier.centerText(style).then(textModifier),
    color,
    style = style,
    maxLines = maxLines,
    overflow = overflow,
    softWrap = softWrap,
    inlineContent = inlineContent,
    onTextLayout = onTextLayout,
)

/** 入力欄の文字を、[Text] と同じ高さに書く */
@Composable
internal fun Modifier.centerField(style: TextStyle): Modifier {
    val measurer = rememberTextMeasurer(cacheSize = 1)
    // 入力欄は、送った分だけ文字の位置が変わるため、別に書いた文字で測る
    return layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val gap = style.gapFromCenter(measurer.measure("0", style).firstBaseline.roundToInt(), this)
        layout(placeable.width, placeable.height) { placeable.place(0, -gap) }
    }
}

/** 折り返す文の左に置く、高さ [height] のものを、[style] で書いた最初の行と中心をそろえる */
@Composable
fun Modifier.centerOnFirstLine(
    style: TextStyle,
    height: Dp,
): Modifier {
    val lineHeight = with(LocalDensity.current) { style.lineHeight.toDp() }
    return padding(top = ((lineHeight - height) / 2).coerceAtLeast(0.dp))
}

private fun Modifier.centerText(style: TextStyle): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val baseline = placeable[FirstBaseline]
        val gap = if (baseline == AlignmentLine.Unspecified) 0 else style.gapFromCenter(baseline, this)
        layout(placeable.width, placeable.height) { placeable.place(0, -gap) }
    }

/** ベースラインが [baseline] にある文字の中心が、行の中心よりどれだけ低いか。単位は画素 */
private fun TextStyle.gapFromCenter(
    baseline: Int,
    density: Density,
): Int =
    with(density) {
        if (!lineHeight.isSpecified || !fontSize.isSpecified) return 0
        val gap = baseline - fontSize.toPx() * CENTER_HEIGHT - lineHeight.toPx() / 2
        // 数式や画像で高くなった行の文字は、行の中心に無くてよい
        if (abs(gap) > fontSize.toPx() * MAX_GAP) 0 else gap.roundToInt()
    }

/** 字の中心の、ベースラインからの高さ。字の大きさに対する割合で、英字の大文字と、数字と、日本語とで、ほぼ同じである */
internal const val CENTER_HEIGHT = 0.37f

/** 書体の余白の偏りによるずれの、字の大きさに対する割合の上限 */
private const val MAX_GAP = 0.2f
