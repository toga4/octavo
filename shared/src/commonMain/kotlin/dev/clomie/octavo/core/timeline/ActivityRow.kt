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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.opensPage
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.label.SmallLabelChip
import dev.clomie.octavo.core.reference.RelatedLine
import dev.clomie.octavo.core.time.toAgoText
import kotlin.time.Instant

/** 1 つの出来事。コメントの列とそろえて、種類のアイコン・起こした人・起きたこと・日時を並べる。[current] は、開いている PR か Issue */
@Composable
internal fun ActivityRow(
    activity: Activity,
    current: ItemRef,
    now: Instant,
    onOpenItem: (ItemRef) -> Unit,
    onOpenCode: (RelatedCode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val main = activity.changes.last()
    val code = main.code
    val open =
        when (code) {
            null -> Modifier
            is RelatedCommit -> Modifier.opens("コミットを開く") { onOpenCode(code) }
            is RelatedPush -> Modifier.opens("前と後を比べる") { onOpenCode(code) }
        }
    Column(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().then(open).padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(LineHeight)) {
                val tint = main.kind.tone.color(OctavoTheme.colors)
                val label = if (main.kind == ActivityKind.Commit) main.kind.text else null
                GlyphIcon(main.kind.glyph, label, size = 14.dp, tint = tint, strokeWidth = 2.4f)
            }
            if (main.kind == ActivityKind.Commit) {
                CommitLine(activity.actor, main, Modifier.weight(1f))
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).heightIn(min = LineHeight),
                ) {
                    activity.actor?.let { Person(it) }
                    activity.changes.forEach { ChangeText(it) }
                }
            }
            Text(
                (now - activity.at).toAgoText(),
                style = OctavoTheme.type.meta,
                color = OctavoTheme.colors.subtle,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        RelatedItems(activity.changes.flatMap { it.items }, current, onOpenItem)
    }
}

/** 数が多くなるコミットは 1 行に収め、作者は絵だけで示す */
@Composable
private fun CommitLine(
    author: Actor?,
    change: Change,
    modifier: Modifier = Modifier,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.heightIn(min = LineHeight),
) {
    author?.let { Avatar(it, Modifier.opensPage(it), size = 16.dp) }
    Text(
        change.value.orEmpty(),
        style = OctavoTheme.type.body,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
    change.commit?.let { ShaText(it.sha) }
}

/** 起きたことと、その対象 */
@Composable
private fun FlowRowScope.ChangeText(change: Change) {
    val type = OctavoTheme.type
    val colors = OctavoTheme.colors
    val valueStyle = if (change.kind.isCommit) type.metaCode else type.body
    Text(change.kind.text, style = type.body, color = colors.subtle)
    if (change.before != null) {
        Text(change.before, style = valueStyle, color = colors.subtle)
        GlyphIcon(Glyph.Forward, "から", size = 12.dp, tint = colors.subtle, strokeWidth = 2.4f)
    }
    if (!change.value.isNullOrEmpty()) Text(change.value, style = valueStyle)
    change.labels.forEach { SmallLabelChip(it) }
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
                .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        GlyphIcon(Glyph.File, null, size = 11.dp, strokeWidth = 2.4f)
        Text("比較", style = OctavoTheme.type.label)
    }

private fun Modifier.opens(
    label: String,
    onClick: () -> Unit,
) = clickable(onClickLabel = label, role = Role.Button, onClick = onClick)

@Composable
private fun ShaText(sha: String) =
    Text(sha.shortCommit(), style = OctavoTheme.type.metaCode, color = OctavoTheme.colors.subtle, maxLines = 1)

@Composable
private fun Person(actor: Actor) =
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.opensPage(actor),
    ) {
        Avatar(actor, size = 16.dp)
        Text(actor.name, style = OctavoTheme.type.label)
    }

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
            minHeight = 32.dp,
            gap = 8.dp,
        ) {
            val look = item.look(OctavoTheme.colors)
            GlyphIcon(look.glyph, look.label, size = 15.dp, tint = look.color, strokeWidth = 2.2f)
        }
    }
    val rest = items.size - shown.size
    if (rest > 0) {
        Text(
            "ほか $rest 件",
            style = OctavoTheme.type.label,
            color = OctavoTheme.colors.subtle,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { isOpen = true }
                    .then(inset)
                    .padding(vertical = 7.dp),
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

private val LineHeight = 20.dp
private const val MAX_ITEMS = 5
