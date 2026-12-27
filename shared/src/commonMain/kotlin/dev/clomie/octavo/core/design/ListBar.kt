package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** [ListBar] の中。絞り込みのように、一覧の上のバーにだけ置く部品は、これを受け手にし、ほかの所に置けないようにする */
class ListBarScope(
    row: RowScope,
) : RowScope by row

/** 一覧の上に置くバー。画面の上と下のタブを切り替えても、一覧の始まりが動かないように、高さをそろえる */
@Composable
fun ListBar(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    content: @Composable ListBarScope.() -> Unit,
) = Row(modifier.fillMaxWidth().heightIn(min = 42.dp), horizontalArrangement, Alignment.CenterVertically) {
    ListBarScope(this).content()
}
