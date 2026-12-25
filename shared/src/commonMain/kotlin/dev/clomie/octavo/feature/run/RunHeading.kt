package dev.clomie.octavo.feature.run

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.actions.badgeColor
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.IdentityLine
import dev.clomie.octavo.core.design.OctavoTheme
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
    now: Instant,
    onOpen: (RunPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    Column(modifier.padding(horizontal = 14.dp)) {
        Text(run.title, style = type.title)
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
        HorizontalDivider(color = colors.line, modifier = Modifier.padding(top = 3.dp))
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
            onClick = {
                val url = "https://github.com/${run.ref.repository}/commit/${run.sha}"
                onOpen(pull?.let { RunPage.Commit(it.ref, run.sha) } ?: RunPage.Web(url))
            },
            style = type.code(12.sp),
        )
    }
}

@Composable
private fun FactRow(
    glyph: Glyph,
    tint: Color,
    text: String,
    detail: String,
    onClick: () -> Unit,
    style: TextStyle = OctavoTheme.type.body,
) {
    val colors = OctavoTheme.colors
    Column {
        Row(
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 35.dp),
        ) {
            GlyphIcon(glyph, null, tint = tint, strokeWidth = 2.2f)
            Text(text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(
                detail,
                style = OctavoTheme.type.body.copy(fontSize = 12.sp),
                color = colors.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider(color = colors.line)
    }
}
