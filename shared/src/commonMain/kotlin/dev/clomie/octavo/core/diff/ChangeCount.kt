package dev.clomie.octavo.core.diff

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/** 追加した行と削除した行の数。変えた行が無ければ、何も描かない */
@Composable
fun ChangeCount(
    additions: Int,
    deletions: Int,
    modifier: Modifier = Modifier,
    isMuted: Boolean = false,
) {
    if (additions + deletions == 0) return
    val colors = OctavoTheme.colors
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = if (isMuted) colors.subtle else colors.added)) { append("+$additions ") }
            withStyle(SpanStyle(color = if (isMuted) colors.subtle else colors.removed)) { append("-$deletions") }
        },
        style = OctavoTheme.type.metaCode,
        maxLines = 1,
        modifier = modifier,
    )
}
