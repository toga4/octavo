package dev.clomie.octavo.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ChoiceMenu
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerOnFirstLine
import dev.clomie.octavo.core.listing.ListRow
import kotlin.time.Instant

/** 通知の 1 行。右端のボタンで完了にし、長く押すと、ほかの操作を選ぶ */
@Composable
internal fun InboxRow(
    item: InboxItem,
    /** 指すものの状態。読むまでは null */
    detail: SubjectDetail?,
    now: Instant,
    onOpen: () -> Unit,
    onPerform: (InboxAction) -> Unit,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    var isChoosing by remember { mutableStateOf(false) }
    Box {
        ListRow(
            item.updatedAt,
            now,
            onOpen,
            icon = { StateIcon(item.subject.kind, detail) },
            title = {
                Text(
                    item.subject.title,
                    style = if (item.isUnread) type.item.copy(fontWeight = FontWeight.SemiBold) else type.item,
                    color = if (item.isUnread) colors.text else colors.subtle,
                )
            },
            onLongClick = { isChoosing = true },
            end = {
                GlyphButton(
                    Glyph.Check,
                    "完了にする",
                    onClick = { onPerform(InboxAction.Finish(item.id)) },
                    glyphSize = 17.dp,
                    tint = colors.subtle,
                )
            },
        ) {
            Text(
                item.subject.placeLabel(),
                style = type.meta,
                color = colors.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(reasonLabel(item.reason), style = type.meta, color = colors.subtle, maxLines = 1)
        }
        if (item.isUnread) UnreadDot()
        ChoiceMenu(isChoosing, choicesFor(item), onClose = { isChoosing = false }, onSelect = onPerform)
    }
}

/** 指すものの状態。読むまでと、状態の無い種類では、種類を見せる */
@Composable
private fun StateIcon(
    kind: SubjectKind,
    detail: SubjectDetail?,
) {
    val colors = OctavoTheme.colors
    val look = detail?.look?.invoke(colors) ?: StateLook(kind.label, kind.glyph, colors.subtle)
    GlyphIcon(
        look.glyph,
        look.label,
        Modifier.centerOnFirstLine(OctavoTheme.type.item, 15.dp),
        size = 15.dp,
        tint = look.color,
        strokeWidth = 2.4f,
    )
}

/** 行の左の余白に、題名の 1 行目の高さに合わせて置く */
@Composable
private fun UnreadDot() =
    Box(
        Modifier
            .padding(start = 3.dp, top = 8.dp)
            .centerOnFirstLine(OctavoTheme.type.item, UnreadSize)
            .size(UnreadSize)
            .background(OctavoTheme.colors.keyword, CircleShape)
            .semantics { contentDescription = "未読" },
    )

private fun choicesFor(item: InboxItem): List<MenuChoice<InboxAction>> =
    buildList {
        if (item.isUnread) add(MenuChoice(InboxAction.MarkRead(item.id), "既読にする"))
        add(MenuChoice(InboxAction.Unsubscribe(item.id), "購読をやめて、完了にする"))
    }

private fun InboxSubject.placeLabel(): String {
    val hasNumber = kind == SubjectKind.Pull || kind == SubjectKind.Issue
    return repository.name + if (hasNumber && number != null) " #$number" else ""
}

private val UnreadSize = 6.dp
