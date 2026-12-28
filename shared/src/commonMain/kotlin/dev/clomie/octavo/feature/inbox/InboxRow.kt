package dev.clomie.octavo.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.SwipeAction
import dev.clomie.octavo.core.design.SwipeRow
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerOnFirstLine
import dev.clomie.octavo.core.listing.DetailScope
import dev.clomie.octavo.core.listing.ListRow
import dev.clomie.octavo.core.settings.InboxSwipes
import dev.clomie.octavo.core.settings.Triage
import dev.clomie.octavo.core.timeline.LatestEvent
import kotlin.time.Instant

/** 通知の 1 行。右へ滑らせると既読に、左へ滑らせると完了にする。長く押すと、まとめて片付けるために選ぶ */
@Composable
internal fun InboxRow(
    item: InboxItem,
    /** 指すものの状態。読むまでは null */
    detail: SubjectDetail?,
    /** 通知が届くまでに、最後に起きたこと。読むまでは null */
    latest: LatestEvent?,
    now: Instant,
    /** 選んでいる途中なら、この行を選んだかどうか。途中でなければ null */
    isSelected: Boolean?,
    /** 片付け終えた通知では null にし、押して開くことだけをできるようにする */
    swipes: InboxSwipes?,
    onOpen: () -> Unit,
    onPerform: (InboxAction) -> Unit,
) {
    val colors = OctavoTheme.colors
    val isSelecting = isSelected != null

    fun swipeOf(triage: Triage?): SwipeAction? =
        triage?.takeIf { !isSelecting && (item.isUnread || it != Triage.MarkRead) }?.toSwipe(colors) {
            onPerform(triage.on(setOf(item.id)))
        }
    SwipeRow(toRight = swipeOf(swipes?.right), toLeft = swipeOf(swipes?.left)) { actions ->
        val toggle = { onPerform(InboxAction.Toggle(item.id)) }
        ListRow(
            item.updatedAt,
            now,
            onClick = if (isSelecting) toggle else onOpen,
            icon = { if (isSelected == null) StateIcon(item.subject.kind, detail) else SelectionMark(isSelected) },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    PlaceLine(item)
                    Title(item)
                }
            },
            actions
                .background(if (isSelected == true) colors.markBackground else colors.background)
                .then(if (isSelected == null) Modifier else Modifier.semantics { selected = isSelected }),
            onLongClick = toggle.takeIf { swipes != null },
        ) { Event(item, latest) }
        if (item.isUnread) UnreadDot()
    }
}

private fun Triage.toSwipe(
    colors: OctavoColors,
    onSwipe: () -> Unit,
): SwipeAction {
    val color =
        when (this) {
            Triage.MarkRead -> colors.accent
            Triage.Finish -> colors.added
            Triage.Unsubscribe -> colors.removed
        }
    return SwipeAction(glyph, label, color, removesRow = this != Triage.MarkRead, onSwipe)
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

/** リポジトリと番号。自分への頼みごとなら、その種類も見せる */
@Composable
private fun PlaceLine(item: InboxItem) =
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        QuietText(item.subject.placeLabel(), Modifier.weight(1f, fill = false))
        requestLabel(item.reason)?.let { QuietText(it) }
    }

/** 通知が届くまでに、最後に起きたこと。読むまでと、読めない種類では、届いた理由を見せる */
@Composable
private fun DetailScope.Event(
    item: InboxItem,
    latest: LatestEvent?,
) {
    if (latest == null) {
        QuietText(reasonLabel(item.reason), Modifier.shrinkable())
        return
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.shrinkable(),
    ) {
        latest.actor?.let {
            Avatar(it, size = 15.dp)
            QuietText(it.name, style = OctavoTheme.type.meta.copy(fontWeight = FontWeight.SemiBold))
        }
        QuietText(latest.describe(), Modifier.weight(1f))
    }
}

@Composable
private fun QuietText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = OctavoTheme.type.meta,
) = Text(
    text,
    style = style,
    color = OctavoTheme.colors.subtle,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

/** 選んでいる途中に、状態のアイコンの代わりに見せる丸 */
@Composable
private fun SelectionMark(isSelected: Boolean) {
    val colors = OctavoTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .centerOnFirstLine(OctavoTheme.type.meta, 15.dp)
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
        Modifier.centerOnFirstLine(OctavoTheme.type.meta, 15.dp),
        size = 15.dp,
        tint = look.color,
        strokeWidth = 2.4f,
    )
}

/** 行の左の余白に、1 行目の高さに合わせて置く */
@Composable
private fun UnreadDot() =
    Box(
        Modifier
            .padding(start = 3.dp, top = 8.dp)
            .centerOnFirstLine(OctavoTheme.type.meta, UnreadSize)
            .size(UnreadSize)
            .background(OctavoTheme.colors.accent, CircleShape)
            .semantics { contentDescription = "Unread" },
    )

private fun InboxSubject.placeLabel(): String {
    val hasNumber = kind == SubjectKind.Pull || kind == SubjectKind.Issue
    return repository.name + if (hasNumber && number != null) " #$number" else ""
}

private val UnreadSize = 6.dp
