package dev.clomie.octavo.core.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/** コメントを付けた行のコード。[side] の版の色で塗る */
@Composable
fun CodeSnippet(
    lines: List<String>,
    side: DiffSide,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    CodeBand(
        lines,
        if (side == DiffSide.After) colors.addedBackground else colors.removedBackground,
        style,
        modifier.clip(CodeShape),
    )
}

/** 1 つの色で塗った行の並び。共通の字下げを除いて見せる。変わる前と後のように、上下に並べて使う */
@Composable
fun CodeBand(
    lines: List<String>,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        lines.joinToString("\n") { it.expandTabs() }.trimIndent(),
        style = style,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.fillMaxWidth().background(color).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** コードを囲む形 */
val CodeShape = RoundedCornerShape(6.dp)
