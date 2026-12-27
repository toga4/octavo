package dev.clomie.octavo.feature.discussion

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.FactPanel
import dev.clomie.octavo.core.design.FactValue
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.IdentityLine
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateBadge
import dev.clomie.octavo.core.design.StateChoice
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.label.labelsFact
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.pick.AddFactLine
import dev.clomie.octavo.core.pick.EditableFact
import dev.clomie.octavo.core.pick.EditableFactLines
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.pickFact
import dev.clomie.octavo.core.pick.rememberFactEditing
import dev.clomie.octavo.core.pick.singlePick
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.reaction.CountChip
import kotlin.time.Instant

/** 題名の下の、状態・書いた人・日時の行 */
@Composable
internal fun StatusLine(
    discussion: Discussion,
    isChanging: Boolean,
    now: Instant,
    onPerform: (DiscussionAction) -> Unit,
) = IdentityLine(discussion.body.author, discussion.body.createdAt, now) {
    val colors = OctavoTheme.colors
    val look = discussion.look(discussion.closedAs, colors)
    // 灰色の状態だけは、文字の色との差を保つために、背景の上の色より暗くする
    val isGray = discussion.closedAs != null
    StateBadge(
        look,
        background = if (isGray) colors.line else look.color,
        contentColor = if (isGray) colors.text else colors.background,
        choices = discussion.stateChoices(colors),
        isChanging = isChanging,
        onChange = { onPerform(DiscussionAction.SetClosed(it)) },
    )
}

/** 開いたままの状態と、閉じる理由。GitHub の Web と同じように、閉じた後は、開き直すことだけを選べる */
private fun Discussion.stateChoices(colors: OctavoColors): List<StateChoice<CloseReason?>> {
    val reasons =
        when {
            closedAs != null && permissions.canReopen -> listOf(closedAs)
            closedAs == null && permissions.canClose -> CloseReason.entries
            else -> return emptyList()
        }
    return listOf(StateChoice<CloseReason?>(null, look(null, colors), isCurrent = closedAs == null)) +
        reasons.mapIndexed { index, reason ->
            StateChoice(reason, look(reason, colors), isCurrent = reason == closedAs, startsGroup = index == 0)
        }
}

/** [closedAs] で閉じたか、null なら開いているときの見せ方 */
private fun Discussion.look(
    closedAs: CloseReason?,
    colors: OctavoColors,
): StateLook =
    when (closedAs) {
        CloseReason.Resolved -> StateLook("Resolved", Glyph.Check, colors.subtle)
        CloseReason.Outdated -> StateLook("Outdated", Glyph.Clock, colors.subtle)
        CloseReason.Duplicate -> StateLook("Duplicate", Glyph.Copy, colors.subtle)
        null if answer != null -> StateLook("Answered", Glyph.Check, colors.done)
        null if category.isAnswerable -> StateLook("Unanswered", Glyph.Talk, colors.added)
        null -> StateLook("Open", Glyph.Talk, colors.added)
    }

/** カテゴリとラベル */
@Composable
internal fun DiscussionFacts(
    discussion: Discussion,
    choices: DiscussionChoices,
    onPerform: (DiscussionAction) -> Unit,
    modifier: Modifier = Modifier,
) = FactPanel(modifier) {
    val facts = listOf(categoryFact(discussion, choices, onPerform), labelsFact(discussion, choices, onPerform))
    val editing = rememberFactEditing()
    EditableFactLines(facts, editing)
    AddFactLine(facts, editing)
}

private fun categoryFact(
    discussion: Discussion,
    choices: DiscussionChoices,
    onPerform: (DiscussionAction) -> Unit,
): EditableFact {
    val category = discussion.category
    val pick =
        singlePick(
            category,
            choices.categories,
            onFind = { onPerform(DiscussionAction.FindCategories) },
            // カテゴリは外せない
            onSet = { if (it != null) onPerform(DiscussionAction.SetCategory(it)) },
        )
    return pickFact(
        Glyph.Shapes,
        "Category",
        hasLine = true,
        pick.takeIf { discussion.permissions.canSetCategory },
        item = { CategoryName(it, Modifier.weight(1f)) },
    ) { CategoryName(category) }
}

@Composable
private fun CategoryName(
    category: DiscussionCategory,
    modifier: Modifier = Modifier,
) = Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    Text(category.emoji, style = OctavoTheme.type.body)
    FactValue(category.name)
}

private fun labelsFact(
    discussion: Discussion,
    choices: DiscussionChoices,
    onPerform: (DiscussionAction) -> Unit,
): EditableFact {
    val labels = discussion.labels
    val pick =
        Pick(
            picked = labels,
            choices = choices.labels,
            onFind = { onPerform(DiscussionAction.FindLabels) },
            onPick = { label ->
                onPerform(DiscussionAction.SetLabel(label, isOn = labels.none { it.id == label.id }))
            },
        )
    return labelsFact(labels, pick.takeIf { discussion.permissions.canSetLabels }, onOpen = null)
}

/** 賛成の数。押すと、自分の賛成を付け外しする。変えられず、数も無ければ見せない */
@Composable
internal fun UpvoteChip(
    upvotes: Upvotes,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!upvotes.canVote && upvotes.count == 0) return
    CountChip(upvotes.count, upvotes.isMine, upvotes.canVote, onChange, modifier) {
        val tint = if (upvotes.isMine) OctavoTheme.colors.accent else OctavoTheme.colors.subtle
        GlyphIcon(Glyph.ArrowUp, "Upvote", size = 13.dp, tint = tint, strokeWidth = 2.6f)
    }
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
