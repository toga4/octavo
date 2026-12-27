package dev.clomie.octavo.core.design

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** その場で開く行の印。押すと動く向きを示し、閉じていれば下、開いていれば上を向く */
@Composable
fun FoldMark(
    isOpen: Boolean,
    modifier: Modifier = Modifier,
) = GlyphIcon(
    if (isOpen) Glyph.Up else Glyph.Down,
    contentDescription = null,
    modifier = modifier,
    size = FoldMarkSize,
    tint = OctavoTheme.colors.subtle,
    strokeWidth = 2.6f,
)

val FoldMarkSize = 13.dp

/** 押すと、別の画面か、続けて選ぶ一覧へ移る行の印 */
@Composable
fun NextMark(modifier: Modifier = Modifier) =
    GlyphIcon(
        Glyph.Next,
        contentDescription = null,
        modifier = modifier,
        size = NextMarkSize,
        tint = OctavoTheme.colors.subtle,
        strokeWidth = 2.6f,
    )

val NextMarkSize = 13.dp

/** 押すと、選ぶメニューが開くボタンの印 */
@Composable
fun MenuMark(
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) = GlyphIcon(
    Glyph.Down,
    contentDescription = null,
    modifier = modifier,
    size = 12.dp,
    tint = tint,
    strokeWidth = 3f,
)
