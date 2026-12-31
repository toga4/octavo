package dev.clomie.octavo.core.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.anchor.AnchorState
import dev.clomie.octavo.core.anchor.markAnchor
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.TimeButton
import dev.clomie.octavo.core.design.opensPage
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.label.SmallLabelChip
import dev.clomie.octavo.core.label.opensLabel
import dev.clomie.octavo.core.reference.RelatedLine
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toShortText
import kotlin.time.Instant

/**
 * 1 つの出来事。コメントの列とそろえて、種類のアイコン・起こした人・起きたこと・日時を並べる。
 *
 * コメントを見分けやすいように、コメントより小さく、控えめな色にする。
 * [current] は、開いている PR か Issue
 */
@Composable
internal fun ActivityRow(
    activity: Activity,
    current: ItemRef,
    now: Instant,
    actions: TimelineActions,
    anchor: AnchorState,
    modifier: Modifier = Modifier,
) {
    val main = activity.changes.last()
    val code = main.code
    val open =
        when (code) {
            null -> Modifier
            is RelatedCommit -> Modifier.opens("View commit") { actions.onOpenCode(code) }
            is RelatedPush -> Modifier.opens("Compare before and after") { actions.onOpenCode(code) }
        }
    Column(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(open)
                    .padding(horizontal = ScreenEdge, vertical = 5.dp)
                    .markAnchor(anchor, activity.id),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(20.dp, LineHeight)) {
                val tint = main.kind.tone.color(OctavoTheme.colors)
                val label = if (main.kind == ActivityKind.Commit) main.kind.text else null
                GlyphIcon(main.kind.glyph, label, size = 12.dp, tint = tint, strokeWidth = 2.4f)
            }
            if (main.kind == ActivityKind.Commit) {
                CommitLine(main, Modifier.weight(1f))
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).heightIn(min = LineHeight),
                ) {
                    activity.actor?.let { Person(it) }
                    activity.changes.forEach { ChangeText(it, actions.onOpenLabel) }
                }
            }
            TimeButton(
                activity.at,
                activity.at.toShortText(now, LocalDatePattern.current),
                Modifier.padding(top = 1.dp),
            )
        }
        RelatedItems(activity.changes.flatMap { it.items }, current, actions.onOpenItem)
    }
}

/** 数が多くなるコミットは、1 行に収める */
@Composable
private fun CommitLine(
    change: Change,
    modifier: Modifier = Modifier,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.heightIn(min = LineHeight),
) {
    QuietText(change.value.orEmpty(), Modifier.weight(1f), maxLines = 1)
    change.commit?.let { ShaText(it.sha) }
}

/** 起きたことと、その対象 */
@Composable
private fun FlowRowScope.ChangeText(
    change: Change,
    onOpenLabel: (Label) -> Unit,
) {
    val type = OctavoTheme.type
    val valueStyle = if (change.kind.isCommit) type.metaCode else type.meta
    QuietText(change.kind.text)
    if (change.before != null) {
        QuietText(change.before, style = valueStyle)
        GlyphIcon(Glyph.Forward, "to", size = 11.dp, tint = OctavoTheme.colors.subtle, strokeWidth = 2.4f)
    }
    if (!change.value.isNullOrEmpty()) QuietText(change.value, style = valueStyle)
    change.labels.forEach { SmallLabelChip(it, Modifier.opensLabel(it, onOpenLabel)) }
    change.people.forEach { Person(it) }
    change.commit?.let { ShaText(it.sha) }
    if (change.push != null) CompareMark()
}

/** 押すと、force push の前と後を比べられることを示す印。行のどこを押しても開く */
@Composable
private fun CompareMark() =
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .background(OctavoTheme.colors.raised, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 1.dp),
    ) {
        GlyphIcon(Glyph.File, null, size = 10.dp, strokeWidth = 2.4f)
        Text("Compare", style = OctavoTheme.type.meta.copy(fontWeight = FontWeight.SemiBold))
    }

private fun Modifier.opens(
    label: String,
    onClick: () -> Unit,
) = clickable(onClickLabel = label, role = Role.Button, onClick = onClick)

@Composable
private fun ShaText(sha: String) = QuietText(sha.shortCommit(), style = OctavoTheme.type.metaCode, maxLines = 1)

@Composable
private fun Person(actor: Actor) =
    QuietText(
        actor.name,
        Modifier.opensPage(actor),
        style = OctavoTheme.type.meta.copy(fontWeight = FontWeight.Medium),
    )

/** コメントの文より小さく、控えめな色の文字 */
@Composable
private fun QuietText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = OctavoTheme.type.meta,
    maxLines: Int = Int.MAX_VALUE,
) = Text(
    text,
    style = style,
    color = OctavoTheme.colors.subtle,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

/** 出来事が指す PR と Issue。続けて足した sub-issue のように多いときは、初めの数件だけを見せる */
@Composable
private fun ColumnScope.RelatedItems(
    items: List<RelatedItem>,
    current: ItemRef,
    onOpen: (ItemRef) -> Unit,
) {
    if (items.isEmpty()) return
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val shown = if (isOpen || items.size <= MAX_ITEMS + 1) items else items.take(MAX_ITEMS)
    val inset = Modifier.padding(start = 42.dp, end = 14.dp)
    shown.forEach { item ->
        RelatedLine(
            title = item.title,
            ref = item.ref,
            current = current,
            onClick = { onOpen(item.ref) },
            modifier = inset,
            minHeight = 28.dp,
            gap = 8.dp,
            style = OctavoTheme.type.meta,
            titleColor = OctavoTheme.colors.subtle,
        ) {
            val look = item.look(OctavoTheme.colors)
            GlyphIcon(look.glyph, look.label, size = 13.dp, tint = look.color, strokeWidth = 2.2f)
        }
    }
    val rest = items.size - shown.size
    if (rest > 0) {
        QuietText(
            "Show $rest more",
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { isOpen = true }
                .then(inset)
                .padding(vertical = 6.dp),
            style = OctavoTheme.type.meta.copy(fontWeight = FontWeight.SemiBold),
        )
    }
}

private fun ActivityKind.Tone.color(colors: OctavoColors): Color =
    when (this) {
        ActivityKind.Tone.Quiet -> colors.subtle
        ActivityKind.Tone.Good -> colors.added
        ActivityKind.Tone.Bad -> colors.removed
        ActivityKind.Tone.Done -> colors.done
    }

private val LineHeight = 18.dp
private const val MAX_ITEMS = 5
