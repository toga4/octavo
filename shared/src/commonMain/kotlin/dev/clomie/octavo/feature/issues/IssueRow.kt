package dev.clomie.octavo.feature.issues

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.SubIssuesBar
import dev.clomie.octavo.core.issue.look
import dev.clomie.octavo.core.listing.AuthorMark
import dev.clomie.octavo.core.listing.CountMark
import dev.clomie.octavo.core.listing.ItemRow
import kotlin.time.Instant

/** Issue の一覧の 1 行。[status] は、GitHub が付けた細かい状態で、読むまでと、無いときに null になる */
@Composable
internal fun IssueRow(
    item: IssueItem,
    status: IssueStatus?,
    now: Instant,
    onClick: () -> Unit,
    /** 1 つのリポジトリの Issue だけを並べる。リポジトリの名前を省き、作者とラベルを見せる */
    isInRepository: Boolean = false,
) {
    ItemRow(
        // 閉じるか開き直した後に、前に読んだ細かい状態を見せない
        look = (status?.takeIf { it.isClosed == item.status.isClosed } ?: item.status).look(OctavoTheme.colors),
        title = item.title,
        label = if (isInRepository) "#${item.ref.number}" else "${item.ref.repo} #${item.ref.number}",
        time = item.updatedAt,
        now = now,
        onClick = onClick,
        labels = if (isInRepository) item.labels else emptyList(),
    ) {
        if (isInRepository) AuthorMark(item.author)
        if (item.assignees.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item.assignees.take(MAX_ASSIGNEES).forEach { Avatar(it, size = 15.dp) }
            }
        }
        if (item.subIssues.total > 0) SubIssues(item.subIssues)
        if (item.pulls.isNotEmpty()) {
            val rest = item.pulls.size - 1
            val text = "#${item.pulls.first()}" + if (rest > 0) " +$rest" else ""
            // 場所が足りないときは、違う数に見えないように、後ろのコメントの数ではなく、ここを省く
            CountMark(Glyph.Open, "Linked pull requests: $text", text, Modifier.weight(1f, fill = false))
        }
        if (item.comments > 0) CountMark(Glyph.Talk, "Comments: ${item.comments}", "${item.comments}")
    }
}

@Composable
private fun SubIssues(count: SubIssueCount) {
    val text = "${count.closed}/${count.total}"
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "sub-issue $text" },
    ) {
        SubIssuesBar(count.closed, count.total, thickness = 5.dp, Modifier.width(26.dp))
        Text(text, style = OctavoTheme.type.meta, color = OctavoTheme.colors.subtle, maxLines = 1)
    }
}

private const val MAX_ASSIGNEES = 3
