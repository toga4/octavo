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
import dev.clomie.octavo.core.artifact.ItemArtifactLines
import dev.clomie.octavo.core.attribute.attributeFacts
import dev.clomie.octavo.core.checks.ChecksLine
import dev.clomie.octavo.core.design.FactPanel
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ReviewerAvatar
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.Reviewer
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.pick.AddFactLine
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.EditableFact
import dev.clomie.octavo.core.pick.EditableFactLines
import dev.clomie.octavo.core.pick.PersonLabel
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickState
import dev.clomie.octavo.core.pick.pickFact
import dev.clomie.octavo.core.pick.rememberFactEditing
import dev.clomie.octavo.core.project.projectFacts
import dev.clomie.octavo.core.reference.RelatedLine
import dev.clomie.octavo.core.relation.FIND_ITEM_HINT
import dev.clomie.octavo.core.relation.IssueChoice
import dev.clomie.octavo.core.relation.IssueStatusIcon
import dev.clomie.octavo.core.relation.RelatedLines
import dev.clomie.octavo.core.relation.relationPick

/** CI の結果・レビュアーと、担当者やラベルなどの属性・マージすると閉じる Issue */
@Composable
internal fun PullFacts(
    pull: Pull,
    state: PullUiState,
    onPerform: (PullAction) -> Unit,
    onOpenChecks: () -> Unit,
    onOpen: (ItemRef) -> Unit,
    onOpenArtifact: (ItemArtifactRef) -> Unit,
    onOpenLabel: (Label) -> Unit,
) = FactPanel {
    val reviewers = reviewersFact(pull, reviewerPick(pull, state.reviewerChoices, onPerform))
    val attributes =
        attributeFacts(
            pull.attributes,
            state.attributeChoices,
            onPerform = { onPerform(PullAction.Attribute(it)) },
            onOpenLabel,
        )
    val projects =
        projectFacts(pull.projects, state.projectChoices, onPerform = { onPerform(PullAction.Project(it)) })
    val facts = listOf(reviewers) + attributes + projects + closingIssuesFact(pull, state, onPerform)
    val editing = rememberFactEditing()
    PullChecksLine(pull, onClick = onOpenChecks)
    EditableFactLines(facts, editing)
    pull.stack?.let { StackLines(it, pull.ref, onOpen) }
    RelatedLines(pull.closingIssues) { issue ->
        RelatedLine(issue.title, issue.ref, pull.ref, onClick = { onOpen(issue.ref) }, relation = "Closes") {
            IssueStatusIcon(issue.status)
        }
    }
    ItemArtifactLines(pull.artifacts, onOpenArtifact, headCommit = pull.headCommit)
    AddFactLine(facts, editing)
}

/** 「Add」から変える、マージすると閉じる Issue */
private fun closingIssuesFact(
    pull: Pull,
    state: PullUiState,
    onPerform: (PullAction) -> Unit,
) = pickFact(
    Glyph.Issue,
    "Closing issues",
    hasLine = false,
    relationPick(
        pull.closingIssues,
        state.issueChoices,
        onFind = { onPerform(PullAction.FindIssues(it)) },
        onSet = { issue, isOn -> onPerform(PullAction.SetClosingIssue(issue, isOn)) },
        isFixed = { it.isLinkedByText },
    ).takeIf { pull.canSetClosingIssues },
    item = { IssueChoice(it, pull.ref, Modifier.weight(1f)) },
    hint = FIND_ITEM_HINT,
)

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

/** レビュアー。承認が足りないと、頼む相手を選ぶまでマージできないことがあるため、まだ選んでいなくても並べる */
@Composable
private fun reviewersFact(
    pull: Pull,
    pick: Pick<Candidate>?,
): EditableFact {
    val colors = OctavoTheme.colors
    return pickFact(
        Glyph.Reviewer,
        "Reviewers",
        hasLine = pull.reviewers.isNotEmpty() || pull.isReviewSatisfied != null,
        pick,
        item = { ReviewerChoice(pull, it) },
        tint =
            when (pull.isReviewSatisfied) {
                true -> colors.added
                false -> colors.removed
                null -> colors.subtle
            },
        showsName = pull.reviewers.isEmpty(),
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
