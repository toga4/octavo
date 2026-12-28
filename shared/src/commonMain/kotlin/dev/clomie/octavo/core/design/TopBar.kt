package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 画面の一番上のバー。左端に戻るボタンを、その右に今いる場所を示す [place] を、右端に [buttons] を置く。
 *
 * 下のタブで開く画面には戻る先が無いため、[onBack] を null にする。
 * [buttons] の残りに [place] が収まらず、読めないほど縮むときは、[place] をバーの下の行に置く。
 */
@Composable
fun TopBar(
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    buttons: @Composable RowScope.() -> Unit = {},
    place: @Composable RowScope.() -> Unit,
) = Layout(
    contents =
        listOf(
            { if (onBack != null) GlyphButton(Glyph.Back, "Back", onBack, glyphSize = 19.dp) },
            { Row(Modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically, place) },
            { Row(verticalAlignment = Alignment.CenterVertically, content = buttons) },
        ),
    modifier = modifier.fillMaxWidth(),
) { (backs, places, buttonRows), constraints ->
    val width = constraints.maxWidth
    val edge = ScreenEdge.roundToPx()
    val back = backs.singleOrNull()?.measure(Constraints())
    val start = back?.width ?: edge
    val end = 4.dp.roundToPx()
    val row = buttonRows.single().measure(Constraints(maxWidth = width - start - end))
    val rest = width - start - end - row.width
    val isBelow = rest < minOf(places.single().maxIntrinsicWidth(Constraints.Infinity), MinPlaceWidth.roundToPx())
    val shown =
        places.single().measure(
            if (isBelow) {
                val inner = width - edge * 2
                Constraints(minWidth = inner, maxWidth = inner, minHeight = 32.dp.roundToPx())
            } else {
                Constraints.fixedWidth(rest)
            },
        )
    val bar = maxOf(40.dp.roundToPx(), back?.height ?: 0, row.height, if (isBelow) 0 else shown.height)
    layout(width, if (isBelow) bar + shown.height else bar) {
        back?.placeRelative(0, (bar - back.height) / 2)
        row.placeRelative(width - end - row.width, (bar - row.height) / 2)
        if (isBelow) shown.placeRelative(edge, bar) else shown.placeRelative(start, (bar - shown.height) / 2)
    }
}

/** ボタンの隣に [TopBar] の場所を置くときの、一番狭い幅 */
private val MinPlaceWidth = 128.dp

/** [TopBar] に見せる、リポジトリや実行の番号のような、今いる場所。題名は、バーの下に大きく見せる */
@Composable
fun PlaceText(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text,
    style = OctavoTheme.type.body.copy(fontSize = 12.5.sp),
    color = OctavoTheme.colors.subtle,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)
