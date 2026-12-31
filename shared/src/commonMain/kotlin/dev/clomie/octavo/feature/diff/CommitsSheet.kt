package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.commit.CommitRow
import dev.clomie.octavo.core.design.BottomSheet
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.LoadingRow
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.text.countText
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toShortText
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * 差分で見るコミットを、新しい順の一覧から選ぶ。下から開く。
 *
 * 押すと 1 つを選ぶ。長く押すと、そのコミットを端にして、次に押したコミットまでをまとめて選ぶ。
 */
@Composable
internal fun CommitsSheet(
    state: CommitsUiState,
    range: CommitRange?,
    onRetry: () -> Unit,
    onPick: (CommitRange?) -> Unit,
    onClose: () -> Unit,
    now: Instant = Clock.System.now(),
) = BottomSheet(onClose) {
    val commits = PickedCommits(state.commits, range, state.reviewed)
    // まとめて選ぶ範囲の、先に決めた端
    var end by remember { mutableStateOf<Commit?>(null) }
    RangeRow("All changes", isPicked = range == null && end == null, hintOf(state, end), onClick = { onPick(null) })
    HorizontalDivider(color = OctavoTheme.colors.line)
    commits.sinceReview?.let { since ->
        RangeRow(
            SINCE_REVIEW,
            isPicked = commits.isSinceReview && end == null,
            hint = if (since.range == null) "No new commits" else countText(since.commits, "commit"),
            onClick = { onPick(since.range) },
            enabled = since.range != null,
        )
        HorizontalDivider(color = OctavoTheme.colors.line)
    }
    state.progress.error?.let { ErrorRow(it, onRetry) }
    if (state.commits == null && state.progress.isLoading) LoadingRow()
    LazyColumn(
        contentPadding = PaddingValues(bottom = 20.dp),
        modifier = Modifier.weight(1f, fill = false),
    ) {
        items(state.commits.orEmpty(), key = { it.sha }) { commit ->
            val isPicked =
                if (end == null) !commits.isSinceReview && commit in commits.picked else commit == end
            Row(verticalAlignment = Alignment.CenterVertically) {
                PickedMark(isPicked)
                CommitRow(
                    commit,
                    commit.committedAt.toShortText(now, LocalDatePattern.current),
                    onClick = { onPick(end?.let { commits.rangeOf(it, commit) } ?: CommitRange(commit.sha)) },
                    onLongClick = { end = commit },
                    longClickLabel = "Select a range from this commit",
                )
            }
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
    }
}

/** コミットが 1 つなら、まとめて選ぶものが無い */
private fun hintOf(
    state: CommitsUiState,
    end: Commit?,
): String =
    when {
        end != null -> "Tap the other end"
        state.commits.orEmpty().size > 1 -> "Long press to select a range"
        else -> ""
    }

/** 決まった範囲を選ぶ行 */
@Composable
private fun RangeRow(
    name: String,
    isPicked: Boolean,
    hint: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) = Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier =
        Modifier
            .fillMaxWidth()
            .clickable(enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 46.dp)
            .padding(end = ScreenEdge),
) {
    PickedMark(isPicked)
    val type = OctavoTheme.type
    val colors = OctavoTheme.colors
    Text(
        name,
        style = type.body.copy(fontWeight = FontWeight.Medium),
        color = if (enabled) colors.text else colors.subtle,
        modifier = Modifier.weight(1f),
    )
    Text(hint, style = type.meta, color = colors.subtle)
}

/** 選んでいない行でも、題名の左端をそろえる */
@Composable
private fun PickedMark(isPicked: Boolean) =
    Box(Modifier.padding(start = ScreenEdge).size(16.dp)) {
        if (isPicked) GlyphIcon(Glyph.Check, "Selected", size = 16.dp, strokeWidth = 2.6f)
    }
