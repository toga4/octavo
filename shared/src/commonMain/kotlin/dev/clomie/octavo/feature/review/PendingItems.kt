package dev.clomie.octavo.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.ConfirmMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.notes.NoteText
import dev.clomie.octavo.core.text.countText

/** GitHub にある、書きかけのレビューのコメント。直すときと 1 つずつ消すときは、差分の会話から行う */
internal fun LazyListScope.pendingItems(
    pending: PendingReview,
    /** 別の変更を送っている間は、捨てられない */
    canDiscard: Boolean,
    onDiscard: () -> Unit,
) {
    item(key = pending.id) { PendingHeading(pending.comments.size, canDiscard, onDiscard) }
    if (pending.text.isNotBlank()) item { PendingItem(place = null, pending.text) }
    items(pending.comments, key = { it.id }) { PendingItem(it.place, it.text) }
}

@Composable
private fun PendingHeading(
    count: Int,
    canDiscard: Boolean,
    onDiscard: () -> Unit,
) = Column {
    HorizontalDivider(color = OctavoTheme.colors.line)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (count == 0) "Pending review" else countText(count, "pending comment"),
            style = OctavoTheme.type.label,
            color = OctavoTheme.colors.warning,
            modifier = Modifier.weight(1f),
        )
        var isOpen by remember { mutableStateOf(false) }
        Box {
            GlyphButton(Glyph.Trash, "Discard review", onClick = { isOpen = true }, glyphSize = 16.dp)
            ConfirmMenu(
                isOpen,
                "The pending comments on GitHub will be gone for good.",
                "Discard review",
                Glyph.Trash,
                onClose = { isOpen = false },
                onConfirm = onDiscard,
                isDangerous = true,
                enabled = canDiscard,
            )
        }
    }
}

@Composable
private fun PendingItem(
    /** PR 全体へのコメントでは null */
    place: String?,
    text: String,
) = Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    if (place != null) Text(place, style = OctavoTheme.type.label.copy(fontSize = 12.sp))
    NoteText(text)
}
