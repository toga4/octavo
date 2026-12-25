package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ReviewerAvatar
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.PersonLabel
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickLine
import dev.clomie.octavo.core.pick.PickState

/** レビュアーを選ぶ一覧。レビューを終えた人を押すと、もう一度頼む */
internal fun reviewerPick(
    pull: Pull,
    choices: Choices<Candidate>,
    onPerform: (PullAction) -> Unit,
): Pick<Candidate>? {
    if (!pull.canSetReviewers) return null
    val reviewers = pull.reviewers.associateBy { it.actor.name }
    return Pick(
        picked = pull.reviewers.map { Candidate(it.actor) },
        choices = choices,
        onFind = { onPerform(PullAction.FindReviewers(it)) },
        onPick = {
            val isRequested = reviewers[it.actor.name]?.isRequested == true
            onPerform(PullAction.SetReviewer(it.actor, isRequested = !isRequested))
        },
        stateOf = {
            when (reviewers[it.actor.name]?.isRequested) {
                null -> PickState.None
                true -> PickState.Picked
                false -> PickState.Again
            }
        },
    )
}

@Composable
private fun RowScope.ReviewerChoice(
    pull: Pull,
    candidate: Candidate,
) {
    val reviewer = pull.reviewers.find { it.actor.name == candidate.actor.name }
    // 結果の印が付いても、名前の左端をそろえる
    Box(Modifier.width(26.dp)) {
        ReviewerAvatar(reviewer ?: Reviewer(candidate.actor, lastReview = null), size = 22.dp)
    }
    PersonLabel(candidate.actor, candidate.name, Modifier.weight(1f))
}

/** 左のアイコンの色は、赤がマージを止めているもの、緑が満たしたもの、灰色がマージに関係しないもの */
@Composable
internal fun ChecksLine(
    pull: Pull,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    val checks = pull.checks
    val tint =
        when {
            checks.isBlocking -> colors.removed
            checks.failed.isEmpty() && checks.running == 0 && checks.passed > 0 -> colors.added
            else -> colors.subtle
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .heightIn(min = 35.dp)
                .semantics(mergeDescendants = true) { contentDescription = "CI" },
    ) {
        GlyphIcon(Glyph.Passed, null, tint = tint)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            checks.failed.take(MAX_FAILED).forEach { name ->
                val color = if (checks.isBlocking) colors.removed else colors.subtle
                IconAndText(
                    Glyph.Close,
                    name,
                    color,
                    type.body.copy(fontWeight = FontWeight.SemiBold),
                    11.dp,
                    3.5f,
                    Modifier.weight(1f, fill = false),
                )
            }
            if (checks.failed.size > MAX_FAILED) {
                Text("他 ${checks.failed.size - MAX_FAILED}", style = type.body, color = colors.subtle, maxLines = 1)
            }
        }
        val count = type.body.copy(fontSize = 12.sp)
        if (checks.running > 0) IconAndText(Glyph.Running, "${checks.running}", colors.subtle, count, 11.dp, 3f)
        if (checks.passed > 0) {
            IconAndText(Glyph.Check, "${checks.passed}", colors.subtle, count, 12.dp, 3.5f, iconTint = colors.added)
        }
    }
}

@Composable
private fun IconAndText(
    glyph: Glyph,
    text: String,
    color: Color,
    style: TextStyle,
    size: Dp,
    strokeWidth: Float,
    modifier: Modifier = Modifier,
    iconTint: Color = color,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        GlyphIcon(glyph, null, size = size, tint = iconTint, strokeWidth = strokeWidth)
        Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** レビュアー・未解決の会話・コミット。レビュアーが多ければ、右の 2 つを残して折り返す。[pick] があれば、レビュアーを選べる */
@Composable
internal fun PeopleLine(
    pull: Pull,
    pick: Pick<Candidate>?,
    onOpenTalk: () -> Unit,
    onOpenCommits: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val count = OctavoTheme.type.body.copy(fontWeight = FontWeight.SemiBold)
    PickLine(pick, label = "レビュアーを選ぶ", hint = "名前", item = { ReviewerChoice(pull, it) }) { button ->
        Row(modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                itemVerticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).heightIn(min = 38.dp).padding(vertical = 9.dp),
            ) {
                val reviewTint =
                    when (pull.isReviewSatisfied) {
                        true -> colors.added
                        false -> colors.removed
                        null -> colors.subtle
                    }
                GlyphIcon(Glyph.Person, "レビュアー", tint = reviewTint)
                pull.reviewers.forEach { ReviewerName(it) }
                // 押せる範囲を広げたまま、行の高さを抑える
                Box(Modifier.height(20.dp).wrapContentHeight(unbounded = true)) { button() }
            }
            LinkCell("未解決の会話", onOpenTalk) {
                GlyphIcon(
                    Glyph.Talk,
                    null,
                    tint = if (pull.unresolvedThreads.value > 0) colors.removed else colors.added,
                )
                Text("${pull.unresolvedThreads}", style = count)
            }
            LinkCell("コミット", onOpenCommits) {
                GlyphIcon(Glyph.Commit, null, tint = colors.subtle)
                Text("${pull.commits}", style = count)
            }
        }
    }
}

@Composable
private fun ReviewerName(reviewer: Reviewer) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReviewerAvatar(reviewer, size = 20.dp)
        Text(
            reviewer.actor.name,
            style = OctavoTheme.type.body.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LinkCell(
    description: String,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
        modifier =
            Modifier
                .clickable(onClickLabel = description, onClick = onClick)
                .heightIn(min = 38.dp)
                .padding(start = 13.dp),
    )
}

private const val MAX_FAILED = 2
