package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 画面の一番上のバー。左端に戻るボタンを、その右に今いる場所を示す [place] を、右端に [buttons] を置く。
 *
 * 下のタブで開く画面には戻る先が無いため、[onBack] を null にする。
 */
@Composable
fun TopBar(
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    buttons: @Composable RowScope.() -> Unit = {},
    place: @Composable RowScope.() -> Unit,
) = Row(
    modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = if (onBack == null) ScreenEdge else 0.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (onBack != null) GlyphButton(Glyph.Back, "Back", onBack, glyphSize = 19.dp)
    Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, place)
    buttons()
}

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
