package dev.clomie.octavo.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.SwipeAction
import dev.clomie.octavo.core.design.SwipeRow
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerOnFirstLine
import dev.clomie.octavo.core.listing.ListRow
import kotlin.time.Instant

/** 通知の 1 行。右へ滑らせると既読に、左へ滑らせると完了にする。長く押すと、まとめて片付けるために選ぶ */
@Composable
internal fun InboxRow(
    item: InboxItem,
    /** 指すものの状態。読むまでは null */
    detail: SubjectDetail?,
    now: Instant,
    /** 選んでいる途中なら、この行を選んだかどうか。途中でなければ null */
    isSelected: Boolean?,
    onOpen: () -> Unit,
    onPerform: (InboxAction) -> Unit,
) {
    val colors = OctavoTheme.colors
    val ids = setOf(item.id)
    val read =
        SwipeAction(Glyph.MailOpen, "既読にする", colors.accent, removesRow = false) {
            onPerform(InboxAction.MarkRead(ids))
        }
    val finish =
        SwipeAction(Glyph.Check, "完了にする", colors.added, removesRow = true) { onPerform(InboxAction.Finish(ids)) }
    val isSelecting = isSelected != null
    SwipeRow(
        toRight = read.takeIf { item.isUnread && !isSelecting },
        toLeft = finish.takeIf { !isSelecting },
    ) { actions ->
        val toggle = { onPerform(InboxAction.Toggle(item.id)) }
        ListRow(
            item.updatedAt,
            now,
            onClick = if (isSelecting) toggle else onOpen,
            icon = { if (isSelected == null) StateIcon(item.subject.kind, detail) else SelectionMark(isSelected) },
            title = { Title(item) },
            actions
                .background(if (isSelected == true) colors.markBackground else colors.background)
                .then(if (isSelected == null) Modifier else Modifier.semantics { selected = isSelected }),
            onLongClick = toggle,
        ) { Details(item) }
        if (item.isUnread) UnreadDot()
    }
}

@Composable
private fun Title(item: InboxItem) {
    val type = OctavoTheme.type
    Text(
        item.subject.title,
        style = if (item.isUnread) type.item.copy(fontWeight = FontWeight.SemiBold) else type.item,
        color = if (item.isUnread) OctavoTheme.colors.text else OctavoTheme.colors.subtle,
    )
}

/** リポジトリと番号・届いた理由 */
@Composable
private fun RowScope.Details(item: InboxItem) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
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

/** 選んでいる途中に、状態のアイコンの代わりに見せる丸 */
@Composable
private fun SelectionMark(isSelected: Boolean) {
    val colors = OctavoTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .centerOnFirstLine(OctavoTheme.type.item, 15.dp)
                .size(15.dp)
                .then(
                    if (isSelected) {
                        Modifier.background(colors.mark, CircleShape)
                    } else {
                        Modifier.border(1.5.dp, colors.subtle, CircleShape)
                    },
                ),
    ) { if (isSelected) GlyphIcon(Glyph.Check, null, size = 10.dp, tint = colors.onMark, strokeWidth = 3.6f) }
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
            .background(OctavoTheme.colors.accent, CircleShape)
            .semantics { contentDescription = "未読" },
    )

private fun InboxSubject.placeLabel(): String {
    val hasNumber = kind == SubjectKind.Pull || kind == SubjectKind.Issue
    return repository.name + if (hasNumber && number != null) " #$number" else ""
}

private val UnreadSize = 6.dp
