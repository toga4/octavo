package dev.clomie.octavo.feature.run

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.actions.badgeColor
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.design.FactPanel
import dev.clomie.octavo.core.design.FactRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.IdentityLine
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.ScreenTitle
import dev.clomie.octavo.core.design.StateBadge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.time.toClockText
import kotlin.time.Instant

/** 題名・状態・始めた人・かかった時間と、実行した PR とコミット */
@Composable
internal fun RunHeading(
    run: Run,
    pull: RunPull?,
    /** false なら、並べる行がそろっていないため、題名と状態だけを見せる */
    showsFacts: Boolean,
    now: Instant,
    onOpen: (RunPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    Column(modifier) {
        Column(Modifier.padding(horizontal = ScreenEdge)) {
            ScreenTitle(run.title)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IdentityLine(run.actor, run.startedAt, now, Modifier.weight(1f)) {
                    val background = run.state.badgeColor(colors)
                    StateBadge<Nothing>(
                        look = run.state.look(colors),
                        background = background,
                        contentColor = if (background == colors.line) colors.text else colors.background,
                        choices = emptyList(),
                        isChanging = false,
                        onChange = {},
                    )
                }
                Text(run.elapsed(now)?.toClockText().orEmpty(), style = type.body, color = colors.subtle)
            }
        }
        if (showsFacts) RunFacts(run, pull, onOpen)
    }
}

/** 実行した PR とコミット */
@Composable
private fun RunFacts(
    run: Run,
    pull: RunPull?,
    onOpen: (RunPage) -> Unit,
) {
    val colors = OctavoTheme.colors
    FactPanel {
        if (pull != null) {
            FactRow(
                pull.state.glyph,
                pull.state.color(colors),
                pull.title,
                "#${pull.ref.number}",
                onClick = { onOpen(RunPage.Pull(pull.ref)) },
            )
        }
        FactRow(
            Glyph.Commit,
            colors.subtle,
            run.sha.shortCommit(),
            run.branch.orEmpty(),
            onClick = { onOpen(RunPage.Commit(run.ref.repository, run.sha)) },
            style = OctavoTheme.type.code(12.sp),
        )
    }
}
