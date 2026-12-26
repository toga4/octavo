package dev.clomie.octavo.feature.run

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.elapsed
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.time.toClockText
import kotlin.time.Instant

/** ジョブの箱。行を押すと、そのジョブのログを開く */
@Composable
internal fun JobBoxView(
    box: JobBox,
    isOpen: Boolean,
    now: Instant,
    onOpen: (Job) -> Unit,
    onToggle: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val rows = if (isOpen) box.rows else box.mainRows
    Column(
        Modifier
            .clip(BoxShape)
            .background(colors.surface)
            .border(1.dp, if (box.hasFailed) colors.removed else colors.line, BoxShape),
    ) {
        if (box.title != null) {
            Text(
                box.title,
                Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                style = OctavoTheme.type.meta,
                color = colors.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            HorizontalDivider(color = colors.line)
        }
        rows.forEach { row -> JobRowView(row, now, onOpen) }
        if (box.isLong) FoldRow(isOpen, box.rows.size - rows.size, onToggle)
    }
}

@Composable
private fun JobRowView(
    row: JobRow,
    now: Instant,
    onOpen: (Job) -> Unit,
) {
    val colors = OctavoTheme.colors
    val look = row.state.look(colors)
    val hasRun = row.state != RunState.Skipped && row.state != RunState.Queued
    BoxRow(
        row.job?.let { job -> Modifier.clickable(onClickLabel = "ログを開く", role = Role.Button) { onOpen(job) } }
            ?: Modifier,
    ) {
        GlyphIcon(look.glyph, look.label, size = 13.dp, tint = look.color, strokeWidth = 3f)
        Text(
            row.name,
            Modifier.weight(1f),
            style = OctavoTheme.type.label,
            color = if (hasRun) colors.text else colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            row.job
                ?.elapsed(now)
                ?.toClockText()
                .orEmpty(),
            style = OctavoTheme.type.meta,
            color = colors.subtle,
            maxLines = 1,
        )
    }
}

/** 見せていない行の数。押すと、すべての行を見せるか、元に戻す */
@Composable
private fun FoldRow(
    isOpen: Boolean,
    hidden: Int,
    onToggle: () -> Unit,
) {
    val colors = OctavoTheme.colors
    BoxRow(Modifier.clickable(role = Role.Button, onClick = onToggle)) {
        GlyphIcon(if (isOpen) Glyph.Up else Glyph.Down, null, size = 13.dp, tint = colors.subtle, strokeWidth = 2.6f)
        Text(if (isOpen) "畳む" else "ほか $hidden", style = OctavoTheme.type.label, color = colors.subtle, maxLines = 1)
    }
}

@Composable
private fun BoxRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) = Row(
    horizontalArrangement = Arrangement.spacedBy(7.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier.fillMaxWidth().heightIn(min = 34.dp).padding(horizontal = 9.dp),
    content = content,
)

private val BoxShape = RoundedCornerShape(8.dp)
