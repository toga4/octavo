package dev.clomie.octavo.core.code

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/** ファイルの木の、深さ [depth] の行の左に空ける幅 */
fun treeIndent(depth: Int): Dp = 12.dp + 14.dp * depth

/** 親のフォルダーの矢印の下へ、縦の線を引く */
fun Modifier.treeGuides(
    depth: Int,
    color: Color,
) = drawBehind {
    repeat(depth) {
        val x = (treeIndent(it) + 6.5.dp).toPx()
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
    }
}

/** ファイルかフォルダーのパス。長ければ、見分けやすい末尾の名前を残して、途中を省く */
@Composable
fun PathText(
    path: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    /** 末尾の名前の色 */
    color: Color = OctavoTheme.colors.text,
) {
    val subtle = OctavoTheme.colors.subtle
    val name = path.substringAfterLast('/')
    Row(modifier) {
        if (name != path) {
            Text(
                path.removeSuffix("/$name"),
                style = style,
                color = subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text("/", style = style, color = subtle)
        }
        Text(name, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
