package dev.clomie.octavo.core.commit

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.checks.ChecksIcon
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.ChangeCount
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.shortCommit

/** コミットの一覧の 1 行 */
@Composable
fun CommitRow(
    commit: Commit,
    /** コミットした時の見せ方 */
    time: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** CI の結果。まだ読んでいないか、見せない一覧では null */
    checks: CheckSummary? = null,
    onLongClick: (() -> Unit)? = null,
    longClickLabel: String? = null,
    /** コミットのあるリポジトリ。1 つのリポジトリの一覧では null */
    place: String? = null,
    /** 右の端に置くボタン */
    action: @Composable () -> Unit = {},
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    val click =
        Modifier.combinedClickable(onLongClickLabel = longClickLabel, onLongClick = onLongClick, onClick = onClick)
    Row(modifier.fillMaxWidth().then(click), verticalAlignment = Alignment.CenterVertically) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f).padding(horizontal = ScreenEdge, vertical = 8.dp),
        ) {
            Text(commit.title, style = type.body.copy(fontWeight = FontWeight.Medium))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    if (place != null) {
                        Text(
                            place,
                            style = type.meta,
                            color = colors.subtle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    Author(commit.author, Modifier.weight(1f, fill = false))
                    Text(commit.sha.shortCommit(), style = type.metaCode, color = colors.subtle, maxLines = 1)
                    ChangeCount(commit.additions, commit.deletions, isMuted = true)
                    // 後から読むため、ほかの項目を動かさないように、最後に置く
                    if (checks != null && !checks.isEmpty) ChecksIcon(checks)
                }
                Text(time, style = type.meta, color = colors.subtle, maxLines = 1)
            }
        }
        action()
    }
}

@Composable
private fun Author(
    author: Actor,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Avatar(author, size = 15.dp)
        Text(
            author.name,
            style = OctavoTheme.type.meta,
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
