package dev.clomie.octavo.core.item

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme

/** 画面の右上の「More」。めったに使わない操作を置く。できる操作が無ければ、ボタンも見せない */
@Composable
fun ItemMenu(
    controls: ItemControls,
    onPerform: (ItemControlAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val entries = controls.entries()
    if (entries.isEmpty()) return
    var isOpen by remember { mutableStateOf(false) }
    var isLocking by remember { mutableStateOf(false) }
    Box(modifier) {
        GlyphButton(Glyph.More, "More", onClick = { isOpen = true }, strokeWidth = 3f)
        ChoiceMenu(
            isOpen,
            entries.map { MenuChoice(it, it.label, opensMore = it.action == null) { GlyphIcon(it.glyph, null) } },
            onClose = { isOpen = false },
            onSelect = { entry -> entry.action?.let(onPerform) ?: run { isLocking = true } },
        )
        ChoiceMenu(
            isLocking,
            LockChoices,
            onClose = { isLocking = false },
            onSelect = { onPerform(ItemControlAction.Lock(it)) },
        )
    }
}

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

/** 「More」の 1 行 */
private class Entry(
    val label: String,
    val glyph: Glyph,
    /** null なら、続けてロックの理由を選ぶ */
    val action: ItemControlAction?,
)

private fun ItemControls.entries(): List<Entry> =
    listOfNotNull(
        if (isSubscribed) {
            Entry("Unsubscribe", Glyph.BellOff, ItemControlAction.SetSubscribed(false))
        } else {
            Entry("Subscribe", Glyph.Bell, ItemControlAction.SetSubscribed(true))
        }.takeIf { canSubscribe },
        Entry(if (isPinned) "Unpin issue" else "Pin issue", Glyph.Pin, ItemControlAction.SetPinned(!isPinned))
            .takeIf { canPin },
        if (isLocked) {
            Entry("Unlock conversation", Glyph.Unlock, ItemControlAction.Unlock)
        } else {
            Entry("Lock conversation", Glyph.Lock, action = null)
        }.takeIf { canLock },
    )

private val LockChoices: List<MenuChoice<LockReason?>> =
    listOf(MenuChoice<LockReason?>(null, "Lock without a reason")) +
        LockReason.entries.map { MenuChoice(it, "Lock as ${it.label}") }
