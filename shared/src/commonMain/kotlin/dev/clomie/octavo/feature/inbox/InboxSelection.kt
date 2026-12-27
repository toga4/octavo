package dev.clomie.octavo.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/** 選んでいる途中に、絞り込みの代わりに上へ置く、選んだ数とすべてを選ぶボタン */
@Composable
internal fun SelectionHeader(
    count: Int,
    onPerform: (InboxAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onClose = { onPerform(InboxAction.ClearSelection) }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = onClose)
    Row(
        // 絞り込みの行と同じ高さにし、選び始めても一覧を動かさない
        modifier.fillMaxWidth().heightIn(min = 42.dp).padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphButton(Glyph.Close, "Clear selection", onClose)
        Text("$count selected", style = OctavoTheme.type.heading, modifier = Modifier.weight(1f).padding(start = 4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .clickable(role = Role.Button) { onPerform(InboxAction.SelectAll) }
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 10.dp),
        ) { Text("Select all", style = OctavoTheme.type.label) }
    }
}

/** 選んだ [items] をまとめて片付けるボタン。画面の下に置く */
@Composable
internal fun SelectionActions(
    items: List<InboxItem>,
    onPerform: (InboxAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val ids = items.mapTo(mutableSetOf()) { it.id }
    Column(modifier.background(colors.surface)) {
        HorizontalDivider(color = colors.line)
        Row(Modifier.fillMaxWidth()) {
            val hasUnread = items.any { it.isUnread }
            ActionCell(Glyph.MailOpen, "Mark as read", isEnabled = hasUnread) { onPerform(InboxAction.MarkRead(ids)) }
            ActionCell(Glyph.Check, "Done") { onPerform(InboxAction.Finish(ids)) }
            ActionCell(Glyph.BellOff, "Unsubscribe") { onPerform(InboxAction.Unsubscribe(ids)) }
        }
    }
}

@Composable
private fun RowScope.ActionCell(
    glyph: Glyph,
    label: String,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
) {
    val tint = if (isEnabled) OctavoTheme.colors.text else OctavoTheme.colors.faint
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .weight(1f)
                .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
                .heightIn(min = 48.dp),
    ) {
        GlyphIcon(glyph, null, size = 17.dp, tint = tint)
        Text(label, style = OctavoTheme.type.label, color = tint, maxLines = 1)
    }
}
