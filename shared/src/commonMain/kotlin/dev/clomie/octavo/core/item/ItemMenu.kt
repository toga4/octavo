package dev.clomie.octavo.core.item

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.MoreItem
import dev.clomie.octavo.core.design.OctavoTheme

/** 日時の右に置く、固定とロックの印 */
@Composable
fun ItemMarks(
    controls: ItemControls,
    modifier: Modifier = Modifier,
) {
    if (!controls.isPinned && !controls.isLocked) return
    Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (controls.isPinned) Mark(Glyph.Pin, "Pinned")
        if (controls.isLocked) Mark(Glyph.Lock, controls.lockReason?.let { "Locked as ${it.label}" } ?: "Locked")
    }
}

@Composable
private fun Mark(
    glyph: Glyph,
    description: String,
) = GlyphIcon(glyph, description, size = 13.dp, tint = OctavoTheme.colors.subtle, strokeWidth = 2.2f)

/** 「More」に置く、購読・固定・ロック。できる操作だけを並べる */
fun ItemControls.moreItems(onPerform: (ItemControlAction) -> Unit): List<MoreItem> =
    listOfNotNull(
        if (isSubscribed) {
            MoreItem("Unsubscribe", Glyph.BellOff) { onPerform(ItemControlAction.SetSubscribed(false)) }
        } else {
            MoreItem("Subscribe", Glyph.Bell) { onPerform(ItemControlAction.SetSubscribed(true)) }
        }.takeIf { canSubscribe },
        MoreItem(if (isPinned) "Unpin issue" else "Pin issue", Glyph.Pin) {
            onPerform(ItemControlAction.SetPinned(!isPinned))
        }.takeIf { canPin },
        if (isLocked) {
            MoreItem("Unlock conversation", Glyph.Unlock) { onPerform(ItemControlAction.Unlock) }
        } else {
            MoreItem("Lock conversation", Glyph.Lock) { isOpen, onClose ->
                ChoiceMenu(isOpen, LockChoices, onClose, onSelect = { onPerform(ItemControlAction.Lock(it)) })
            }
        }.takeIf { canLock },
    )

private val LockChoices: List<MenuChoice<LockReason?>> =
    listOf(MenuChoice<LockReason?>(null, "Lock without a reason")) +
        LockReason.entries.map { MenuChoice(it, "Lock as ${it.label}") }
