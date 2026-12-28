package dev.clomie.octavo.core.post

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.ToggleChip
import dev.clomie.octavo.core.settings.ActivityOrder

/** PR と Issue のアクティビティの上に置く行。左に絞り込みの [filters] を横に送れるように並べ、右端に並び順を変えるボタンを置く */
@Composable
fun ActivityBar(
    order: ActivityOrder,
    onArrange: (ActivityOrder) -> Unit,
    modifier: Modifier = Modifier,
    filters: @Composable () -> Unit,
) {
    val colors = OctavoTheme.colors
    Column(modifier.background(colors.background)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = ScreenEdge, end = 4.dp),
        ) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { filters() }
            OrderButton(order, onArrange)
        }
        HorizontalDivider(color = colors.line)
    }
}

/** 会話だけに絞り込むボタン */
@Composable
fun CommentsFilter(
    /** まだ数えていなければ null */
    count: Int?,
    isOn: Boolean,
    onToggle: () -> Unit,
) = ToggleChip("Comments", count, isOn, onToggle, glyph = Glyph.Talk)

/** 今の並び順。押すと逆の順にする */
@Composable
private fun OrderButton(
    order: ActivityOrder,
    onArrange: (ActivityOrder) -> Unit,
) {
    val subtle = OctavoTheme.colors.subtle
    val isNewestFirst = order == ActivityOrder.NewestFirst
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(CircleShape)
                .clickable(
                    onClickLabel = if (isNewestFirst) "Show oldest first" else "Show newest first",
                    role = Role.Button,
                ) { onArrange(order.reversed()) }
                .heightIn(min = 42.dp)
                .padding(horizontal = 10.dp),
    ) {
        GlyphIcon(if (isNewestFirst) Glyph.NewestFirst else Glyph.OldestFirst, null, size = 15.dp, tint = subtle)
        Text(if (isNewestFirst) "Newest" else "Oldest", style = OctavoTheme.type.label, color = subtle)
    }
}

/** PR か Issue の全体へのコメントを書き始める、画面の下の欄 */
@Composable
fun CommentField(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Column(modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) {
        HorizontalDivider(color = colors.line)
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(1.dp, colors.line, CircleShape)
                    .clickable(role = Role.Button, onClick = onClick)
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 16.dp),
        ) { Text("Add a comment", style = OctavoTheme.type.body, color = colors.subtle) }
    }
}
