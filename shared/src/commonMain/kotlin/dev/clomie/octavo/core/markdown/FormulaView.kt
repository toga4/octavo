package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.clomie.octavo.core.design.LoadedImage
import dev.clomie.octavo.core.formula.Formula
import dev.clomie.octavo.core.formula.FormulaResult
import kotlin.io.encoding.Base64
import kotlin.math.roundToInt

/** 文から分けた数式。中央に置き、幅に収まらなければ横に送る。描けなければ、元の文を見せる */
@Composable
internal fun EquationBlock(
    equation: MarkdownBlock.Equation,
    style: TextStyle,
    actions: MarkdownActions,
) {
    val formula = equation.formula
    DrawFormulas(listOf(formula), actions.formulas)
    when (val result = actions.formulas[formula]) {
        null -> {
            Spacer(Modifier.height(PlaceholderHeight))
        }

        FormulaResult.Failed -> {
            CodeBlock(formula.toCode(), actions)
        }

        is FormulaResult.Drawn -> {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.horizontalScroll(rememberScrollState())) {
                    FormulaImage(formula, result, style, SCALE)
                }
            }
        }
    }
}

private fun Formula.toCode() =
    MarkdownBlock.Code(source.lines().map { MarkdownBlock.CodeLine(listOf(MarkdownSpan(it))) }, source)

/** [style] の文の中に置く数式。キーは [inlineId] である */
@Composable
internal fun rememberInlineFormulas(
    results: Map<Formula, FormulaResult?>,
    style: TextStyle,
): Map<String, InlineTextContent> {
    if (results.isEmpty()) return emptyMap()
    val center = rememberTextCenter(style)
    return remember(results, style, center) {
        buildMap {
            for ((formula, result) in results) {
                if (result is FormulaResult.Drawn) put(formula.inlineId, inlineFormula(formula, result, style, center))
            }
        }
    }
}

internal val Formula.inlineId: String get() = "formula:$source"

/**
 * 文字の中央に合わせて場所を空け、その上か下の端に数式を寄せて、ベースラインを文とそろえる。
 *
 * [center] は、文字の中央の、ベースラインからの高さである。行は、高い数式があるときだけ広がる。
 */
private fun inlineFormula(
    formula: Formula,
    drawn: FormulaResult.Drawn,
    style: TextStyle,
    center: Float,
): InlineTextContent {
    val scale = minOf(SCALE, MAX_INLINE_WIDTH / drawn.width)
    val above = drawn.ascent * scale - center
    val below = drawn.descent * scale + center
    val placeholder =
        Placeholder(
            width = (drawn.width * scale).em,
            height = (2 * maxOf(above, below)).em,
            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
        )
    return InlineTextContent(placeholder) {
        Box(Modifier.fillMaxSize(), if (above > below) Alignment.TopCenter else Alignment.BottomCenter) {
            FormulaImage(formula, drawn, style, scale)
        }
    }
}

/** 文字の中央に合わせて空けた場所の中央の、ベースラインからの高さ。文字の大きさに対する倍率で返す */
@Composable
private fun rememberTextCenter(style: TextStyle): Float {
    val measurer = rememberTextMeasurer()
    val fontSize = with(LocalDensity.current) { style.fontSize.toPx() }
    return remember(measurer, style, fontSize) {
        val text = buildAnnotatedString { appendInlineContent("center") }
        val center = Placeholder(1.em, 1.em, PlaceholderVerticalAlign.TextCenter)
        val line = measurer.measure(text, style, placeholders = listOf(AnnotatedString.Range(center, 0, text.length)))
        (line.firstBaseline - checkNotNull(line.placeholderRects.single()).center.y) / fontSize
    }
}

@Composable
private fun FormulaImage(
    formula: Formula,
    drawn: FormulaResult.Drawn,
    style: TextStyle,
    scale: Float,
) {
    val color = style.color.takeOrElse { LocalContentColor.current }
    val density = LocalDensity.current
    val size =
        with(density) {
            val em = style.fontSize.toPx() * scale
            IntSize((drawn.width * em).roundToInt(), ((drawn.ascent + drawn.descent) * em).roundToInt())
        }
    LoadedImage(
        rememberDrawnRequest(remember(drawn, color) { drawn.toUrl(color) }, size),
        contentDescription = formula.source,
        // 画素の数と大きさをそろえ、拡大や縮小でぼやけないようにする
        contentScale = ContentScale.FillBounds,
        modifier = with(density) { Modifier.size(size.width.toDp(), size.height.toDp()) },
    )
}

private fun FormulaResult.Drawn.toUrl(color: Color): String {
    val hex = "#" + (color.toArgb() and RGB_MASK).toString(radix = 16).padStart(6, '0')
    return "data:image/svg+xml;base64," + Base64.encode(svg.replace("currentColor", hex).encodeToByteArray())
}

/** 数式の書体は小文字が低いため、GitHub の Web と同じく、小文字の高さが文とそろうように大きくする */
private const val SCALE = 1.15f

/** 文の中の数式の幅の上限 (em)。画面の幅に収まらない数式は、途中で切れるため、縮める */
private const val MAX_INLINE_WIDTH = 26f
private const val RGB_MASK = 0xFFFFFF
private val PlaceholderHeight = 40.dp
