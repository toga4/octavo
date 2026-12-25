package dev.clomie.octavo.core.notes

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.OutlinedPillButton
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.Text

/** レビューを送る画面を開く。一緒に送るコメントが [count] 件あれば、印の色で数を見せる */
@Composable
fun ReviewButton(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (count == 0) {
        OutlinedPillButton(onClick, modifier) { Text("レビュー") }
    } else {
        val colors = OctavoTheme.colors
        PillButton(onClick, modifier, color = colors.mark, contentColor = colors.onMark) { Text("レビュー $count") }
    }
}
