package dev.clomie.octavo.feature.pulls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.NoteCount
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ReviewerAvatar
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PartialCount
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.time.toShortText
import kotlin.time.Instant

/** PR の一覧の 1 行。左端のアイコンは PR の状態で、CI の失敗は題名の下の行に示す */
@Composable
internal fun PullRow(
    item: PullItem,
    status: PullStatus?,
    showAuthor: Boolean,
    noteCount: Int,
    now: Instant,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Column(Modifier.clickable(onClick = onClick)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 11.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
        ) {
            GlyphIcon(
                item.state.glyph,
                item.state.name,
                Modifier.padding(top = 2.dp),
                size = 15.dp,
                tint = item.state.color(colors),
                strokeWidth = 2.4f,
            )
            Column(Modifier.weight(1f)) {
                Text(item.title, style = OctavoTheme.type.item)
                DetailLine(item, status, showAuthor, noteCount, now)
            }
        }
        HorizontalDivider(color = colors.line)
    }
}

@Composable
private fun DetailLine(
    item: PullItem,
    status: PullStatus?,
    showAuthor: Boolean,
    noteCount: Int,
    now: Instant,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(end = 9.dp),
        ) {
            Text("${item.ref.repo} #${item.ref.number}", style = type.meta, color = colors.subtle, maxLines = 1)
            // CI は、対応が要る失敗だけを示す。成功の印は、レビューの承認と見間違える
            val failed = status?.checks?.failed.orEmpty()
            // 長い名前は、後ろの項目に場所を空けて省く
            if (failed.isNotEmpty()) FailedChecks(failed, Modifier.weight(1f, fill = false))
            if (showAuthor) {
                Author(item.author)
            } else if (item.reviewers.isNotEmpty()) {
                Reviewers(item.reviewers)
            }
            if (status != null) {
                Text(
                    "+${status.additions} -${status.deletions}",
                    style = type.metaCode,
                    color = colors.subtle,
                    maxLines = 1,
                )
            }
            if (item.unresolvedThreads.value > 0) UnresolvedThreads(item.unresolvedThreads)
            if (noteCount > 0) NoteCount(noteCount)
        }
        Text((now - item.updatedAt).toShortText(), style = type.meta, color = colors.subtle, maxLines = 1)
    }
}

@Composable
private fun Author(author: Actor) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(author, size = 15.dp)
        Text(author.name, style = OctavoTheme.type.meta, color = OctavoTheme.colors.subtle, maxLines = 1)
    }
}

/** 失敗した CI のチェックの印と名前。2 つ以上あれば、最初の名前と残りの数を示す */
@Composable
private fun FailedChecks(
    names: List<String>,
    modifier: Modifier = Modifier,
) {
    val color = OctavoTheme.colors.removed
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        GlyphIcon(Glyph.Close, "CI が失敗", size = 12.dp, tint = color, strokeWidth = 3f)
        Text(
            if (names.size > 1) "${names.first()} 他 ${names.size - 1}" else names.first(),
            style = OctavoTheme.type.meta.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@Composable
private fun Reviewers(reviewers: List<Reviewer>) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        reviewers.take(MAX_REVIEWERS).forEach { reviewer -> ReviewerAvatar(reviewer, size = 15.dp) }
    }
}

@Composable
private fun UnresolvedThreads(count: PartialCount) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "未解決の会話 $count" },
    ) {
        GlyphIcon(Glyph.Talk, null, size = 12.dp, tint = colors.subtle, strokeWidth = 2.4f)
        Text("$count", style = OctavoTheme.type.meta, color = colors.subtle)
    }
}

private const val MAX_REVIEWERS = 3
