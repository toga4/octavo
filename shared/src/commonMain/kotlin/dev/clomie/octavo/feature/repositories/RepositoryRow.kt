package dev.clomie.octavo.feature.repositories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.listing.CountMark
import dev.clomie.octavo.core.listing.ListRow
import kotlin.time.Instant

/** リポジトリの一覧の 1 行。[status] は、読むまでと、読めないときに null になる */
@Composable
internal fun RepositoryRow(
    item: RepositoryItem,
    status: RepositoryStatus?,
    isPinned: Boolean,
    now: Instant,
    onClick: () -> Unit,
) = ListRow(
    time = item.pushedAt,
    now = now,
    onClick = onClick,
    icon = { Avatar(item.owner, Modifier.padding(top = 1.dp)) },
    title = { Title(item, isPinned) },
) {
    if (item.branch != null) Branch(item.branch, status?.checks, Modifier.weight(1f, fill = false))
    if (status != null) {
        if (status.version != null) {
            CountMark(
                Glyph.Tag,
                "最新の版 ${status.version}",
                status.version,
                Modifier.weight(1f, fill = false),
            )
        }
        CountMark(Glyph.Open, "開いている PR ${status.pulls}", "${status.pulls}")
        CountMark(Glyph.Issue, "開いている Issue ${status.issues}", "${status.issues}")
    }
}

@Composable
private fun Title(
    item: RepositoryItem,
    isPinned: Boolean,
) {
    val colors = OctavoTheme.colors
    val owner = SpanStyle(color = colors.subtle, fontWeight = FontWeight.Normal)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                buildAnnotatedString {
                    withStyle(owner) { append("${item.ref.owner}/") }
                    append(item.ref.name)
                },
                style = OctavoTheme.type.item.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (item.isPrivate) {
                GlyphIcon(Glyph.Lock, "非公開", size = 12.dp, tint = colors.subtle, strokeWidth = 2.4f)
            }
        }
        if (isPinned) {
            GlyphIcon(Glyph.Star, "上に固定している", size = 14.dp, tint = colors.subtle, isFilled = true)
        }
    }
}

/** 既定のブランチと、その CI の結果。CI を読むまでは、名前だけを見せる */
@Composable
private fun Branch(
    name: String,
    checks: CheckSummary?,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        if (checks != null) {
            val state =
                when {
                    checks.failed.isNotEmpty() -> RunState.Failed
                    checks.running > 0 -> RunState.Running
                    checks.passed > 0 -> RunState.Passed
                    else -> null
                }
            val look = state?.look(colors)
            GlyphIcon(
                look?.glyph ?: Glyph.Minus,
                "CI ${look?.label ?: "なし"}",
                size = 12.dp,
                tint = look?.color ?: colors.subtle,
                strokeWidth = 3.4f,
            )
        }
        Text(
            name,
            style = OctavoTheme.type.meta,
            color = colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
