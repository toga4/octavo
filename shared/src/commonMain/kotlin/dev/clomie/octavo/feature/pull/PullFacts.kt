package dev.clomie.octavo.feature.pull

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.checks.ChecksLine
import dev.clomie.octavo.core.design.FactPanel
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ReviewerAvatar
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.label.LabelsLine
import dev.clomie.octavo.core.label.labelPick
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.PersonLabel
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickLine
import dev.clomie.octavo.core.pick.PickState

/** CI の結果・レビュアー・ラベル */
@Composable
internal fun PullFacts(
    pull: Pull,
    state: PullUiState,
    onPerform: (PullAction) -> Unit,
    onOpenChecks: () -> Unit,
) = FactPanel {
    PullChecksLine(pull, onClick = onOpenChecks)
    ReviewersLine(pull, reviewerPick(pull, state.reviewerChoices, onPerform))
    val labelPick =
        labelPick(
            pull.labels,
            state.labelChoices,
            onFind = { onPerform(PullAction.FindLabels) },
            onSet = { label, isOn -> onPerform(PullAction.SetLabel(label, isOn)) },
        ).takeIf { pull.canSetLabels }
    if (pull.labels.isNotEmpty() || labelPick != null) LabelsLine(pull.labels, labelPick)
}

/** レビュアーを選ぶ一覧。レビューを終えた人を押すと、もう一度頼む */
private fun reviewerPick(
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
private fun PullChecksLine(
    pull: Pull,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val checks = pull.checks
    val failure = if (checks.isBlocking) colors.removed else colors.subtle
    ChecksLine(
        checks,
        tint = if (checks.isBlocking || !checks.isPassed) failure else colors.added,
        failure,
        Modifier.clickable(onClick = onClick),
    )
}

/** レビュアー。[pick] があれば、選べる */
@Composable
private fun ReviewersLine(
    pull: Pull,
    pick: Pick<Candidate>?,
) {
    val colors = OctavoTheme.colors
    val tint =
        when (pull.isReviewSatisfied) {
            true -> colors.added
            false -> colors.removed
            null -> colors.subtle
        }
    PickLine(
        Glyph.Person,
        "Reviewers",
        isEmpty = pull.reviewers.isEmpty(),
        pick,
        item = { ReviewerChoice(pull, it) },
        tint = tint,
    ) { pull.reviewers.forEach { ReviewerName(it) } }
}

@Composable
private fun ReviewerName(reviewer: Reviewer) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReviewerAvatar(reviewer, size = 20.dp, background = OctavoTheme.colors.surface)
        Text(
            reviewer.actor.name,
            style = OctavoTheme.type.body.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
