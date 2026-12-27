package dev.clomie.octavo.feature.runs

import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.actions.Gate
import dev.clomie.octavo.core.actions.RunEvent
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.actions.toLabel
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.listing.CountMark
import dev.clomie.octavo.core.listing.ItemRow
import dev.clomie.octavo.core.time.toClockText
import kotlin.time.Instant

/** Actions の一覧の 1 行 */
@Composable
internal fun RunRow(
    run: RunItem,
    /** 承認待ちの実行が待っている environment。まだ読んでいなければ空 */
    gates: List<Gate>,
    now: Instant,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    val look = run.state.look(colors)
    ItemRow(
        look = look,
        title = run.title,
        label = "${run.workflow} #${run.number}",
        time = run.startedAt,
        now = now,
        onClick = onClick,
    ) {
        val strong = type.meta.copy(fontWeight = FontWeight.SemiBold)
        if (run.state == RunState.Waiting) {
            Text(
                gates.toLabel() ?: look.label,
                style = strong,
                color = look.color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 180.dp),
            )
        }
        RunEvent.wordOf(run.event)?.let { Text(it, style = strong, color = colors.subtle, maxLines = 1) }
        // 長い名前は、後ろの項目に場所を空けて省く
        run.branch?.let { CountMark(Glyph.Branch, "Branch $it", it, Modifier.weight(1f, fill = false)) }
        Avatar(run.actor, size = 14.dp)
        run.elapsed(now)?.let { Text(it.toClockText(), style = type.meta, color = colors.subtle, maxLines = 1) }
    }
}
