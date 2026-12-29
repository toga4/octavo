package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuMark
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.shortCommit
import dev.clomie.octavo.core.text.countText

/** PR の差分で見るコミットと、それを選び直す操作 */
class CommitPicker(
    val commits: PickedCommits,
    /** 一覧を開いて選ぶ */
    val onChoose: () -> Unit,
    val onPick: (CommitRange) -> Unit,
)

/** PR のどのコミットの変更を見ているか。押すと選び直せる。1 つのコミットなら、前と後のコミットへ移れる */
@Composable
internal fun CommitRangeBar(
    picker: CommitPicker,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val commits = picker.commits
    val range = commits.range
    Column(modifier.background(colors.surface)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .weight(1f)
                        .clickable(onClickLabel = "Choose commits", role = Role.Button, onClick = picker.onChoose)
                        .heightIn(min = 38.dp)
                        .padding(start = ScreenEdge, top = 4.dp, end = ScreenEdge, bottom = 4.dp),
            ) {
                GlyphIcon(Glyph.Commit, null, size = 14.dp, tint = colors.subtle, strokeWidth = 2.4f)
                Text(
                    commits.title(),
                    style = OctavoTheme.type.label,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                MenuMark(tint = colors.subtle)
                val note = if (range == null) commits.all?.let { countText(it.size, "commit") } else commits.place
                if (note != null) Text(note, style = OctavoTheme.type.meta, color = colors.subtle, maxLines = 1)
            }
            if (range?.isSingle == true) {
                StepButton(Glyph.Back, "Previous commit", commits.older, picker.onPick)
                StepButton(Glyph.Next, "Next commit", commits.newer, picker.onPick)
            }
        }
        HorizontalDivider(color = colors.line)
    }
}

/** [to] が null なら、その向きにコミットが無い */
@Composable
private fun StepButton(
    glyph: Glyph,
    label: String,
    to: CommitRange?,
    onPick: (CommitRange) -> Unit,
) = GlyphButton(glyph, label, onClick = { to?.let(onPick) }, size = 38.dp, glyphSize = 16.dp, enabled = to != null)

/** 一覧を読むまでは、コミットの題名の代わりに番号を見せる */
private fun PickedCommits.title(): String =
    when {
        range == null -> "All changes"
        isSinceReview -> SINCE_REVIEW
        range.isSingle -> picked.firstOrNull()?.title ?: range.newest.shortCommit()
        else -> countText(picked.size, "commit")
    }

/** GitHub の Web と同じ言葉 */
internal const val SINCE_REVIEW = "Changes since your last review"
