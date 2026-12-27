package dev.clomie.octavo.feature.discussion

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.IdentityLine
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateBadge
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.label.LabelChip
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.post.Post
import kotlin.math.roundToInt
import kotlin.time.Instant

/** 題名の下の、状態・書いた人・日時・カテゴリ・ラベル */
@Composable
internal fun DiscussionFacts(
    discussion: Discussion,
    now: Instant,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    IdentityLine(discussion.body.author, discussion.body.createdAt, now) { DiscussionBadge(discussion) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 3.dp),
    ) {
        val category = discussion.category
        Row(Modifier.padding(end = 5.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Text(category.emoji, style = OctavoTheme.type.label)
            Text(category.name, style = OctavoTheme.type.label)
        }
        discussion.labels.forEach { LabelChip(it.name, it.color) }
    }
}

@Composable
private fun DiscussionBadge(discussion: Discussion) {
    val colors = OctavoTheme.colors
    val look =
        when {
            discussion.closedAs == CloseReason.Resolved -> StateLook("Resolved", Glyph.Check, colors.subtle)
            discussion.closedAs == CloseReason.Outdated -> StateLook("Outdated", Glyph.Clock, colors.subtle)
            discussion.closedAs == CloseReason.Duplicate -> StateLook("Duplicate", Glyph.Copy, colors.subtle)
            discussion.answer != null -> StateLook("Answered", Glyph.Check, colors.done)
            discussion.category.isAnswerable -> StateLook("Unanswered", Glyph.Talk, colors.added)
            else -> StateLook("Open", Glyph.Talk, colors.added)
        }
    // 灰色の状態だけは、文字の色との差を保つために、背景の上の色より暗くする
    val isGray = discussion.closedAs != null
    StateBadge<Unit>(
        look,
        background = if (isGray) colors.line else look.color,
        contentColor = if (isGray) colors.text else colors.background,
        choices = emptyList(),
        isChanging = false,
        onChange = {},
    )
}

/** 答えに選ばれた印 */
@Composable
internal fun AnswerMark(modifier: Modifier = Modifier) =
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        val color = OctavoTheme.colors.done
        GlyphIcon(Glyph.Check, null, size = 14.dp, tint = color, strokeWidth = 2.6f)
        Text("Answer", style = OctavoTheme.type.label, color = color)
    }

/** 本文のすぐ下に見せる、答えに選ばれた文 */
@Composable
internal fun AnswerView(
    answer: Post,
    actions: MarkdownActions,
    now: Instant,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .fillMaxWidth()
            .border(1.dp, OctavoTheme.colors.done, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        AnswerMark()
        IdentityLine(answer.author, answer.createdAt, now) {}
        // リアクションと書き換えは、コメントの一覧にある元の文でできる
        MarkdownView(answer.body, actions)
    }
}

/** 投票の、選択肢ごとの数 */
@Composable
internal fun PollView(
    poll: Poll,
    modifier: Modifier = Modifier,
) = Column(
    modifier
        .fillMaxWidth()
        .background(OctavoTheme.colors.surface, RoundedCornerShape(10.dp))
        .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    Text(poll.question, style = OctavoTheme.type.item)
    poll.options.forEach { PollLine(it, poll.total) }
    Text(
        if (poll.total == 1) "1 vote" else "${poll.total} votes",
        style = OctavoTheme.type.meta,
        color = OctavoTheme.colors.subtle,
    )
}

@Composable
private fun PollLine(
    option: PollOption,
    total: Int,
) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    val colors = OctavoTheme.colors
    val share = if (total == 0) 0f else option.count.toFloat() / total
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (option.isMine) GlyphIcon(Glyph.Check, "Your vote", size = 14.dp, tint = colors.accent, strokeWidth = 2.6f)
        Text(option.text, style = OctavoTheme.type.body, modifier = Modifier.weight(1f))
        Text("${(share * PERCENT).roundToInt()}%", style = OctavoTheme.type.meta, color = colors.subtle)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(colors.line),
    ) {
        Box(Modifier.fillMaxWidth(share).height(6.dp).background(colors.accent))
    }
}

private const val PERCENT = 100
