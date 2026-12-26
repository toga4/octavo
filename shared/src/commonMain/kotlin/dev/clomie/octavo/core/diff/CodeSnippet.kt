package dev.clomie.octavo.core.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.SyntaxColors
import dev.clomie.octavo.core.design.Text

/** コメントを付けた、[path] のファイルの行のコード。[side] の版の色で塗る */
@Composable
fun CodeSnippet(
    path: String,
    lines: List<String>,
    side: DiffSide,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    CodeBand(
        path,
        lines,
        if (side == DiffSide.After) colors.addedBackground else colors.removedBackground,
        style,
        modifier.clip(CodeShape),
    )
}

/** 1 つの色で塗った行の並び。共通の字下げを除いて見せる。変わる前と後のように、上下に並べて使う */
@Composable
fun CodeBand(
    path: String,
    lines: List<String>,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    val syntax = OctavoTheme.colors.syntax
    Text(
        remember(path, lines, syntax) { highlight(path, lines, syntax) },
        style = style,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth().background(color).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

private fun highlight(
    path: String,
    lines: List<String>,
    syntax: SyntaxColors,
): AnnotatedString {
    val shown = lines.joinToString("\n") { it.expandTabs() }.trimIndent().lines()
    return buildAnnotatedString {
        SourceLine.readAll(path, shown).forEachIndexed { index, line ->
            if (index > 0) append('\n')
            append(line.toAnnotatedString(columns = null, syntax))
        }
    }
}

/** コードを囲む形 */
val CodeShape = RoundedCornerShape(6.dp)
