package dev.clomie.octavo.feature.issue

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.pick.EditableFact
import dev.clomie.octavo.core.pick.pickFact
import dev.clomie.octavo.core.reference.RelatedLine
import dev.clomie.octavo.core.relation.FIND_ITEM_HINT
import dev.clomie.octavo.core.relation.IssueChoice
import dev.clomie.octavo.core.relation.PullChoice
import dev.clomie.octavo.core.relation.PullStateIcon
import dev.clomie.octavo.core.relation.RelatedIssue
import dev.clomie.octavo.core.relation.RelatedLines
import dev.clomie.octavo.core.relation.relationPick

/** 題名の下に行を並べる関係か、artifact がある。sub-issue は、本文の下に並べる */
internal val Issue.hasRelated: Boolean
    get() = duplicateOf != null || parent != null || (blockedBy + blocking + pulls + artifacts).isNotEmpty()

/** 親の Issue・ブロックの関係・つながっている PR。押すと開く */
@Composable
internal fun RelationLines(
    issue: Issue,
    onOpen: (ItemRef) -> Unit,
) {
    val colors = OctavoTheme.colors
    issue.parent?.let { parent ->
        RelatedLine(parent.title, parent.ref, issue.ref, onClick = { onOpen(parent.ref) }) {
            GlyphIcon(Glyph.ArrowUp, "Parent issue", tint = colors.subtle)
        }
    }
    RelatedLines(issue.blockedBy) { blocker ->
        // 閉じた Issue は、もう進むのを止めていない
        val tint = if (blocker.status.isClosed) colors.subtle else colors.removed
        RelatedLine(
            blocker.title,
            blocker.ref,
            issue.ref,
            onClick = { onOpen(blocker.ref) },
            relation = "Blocked by",
        ) { GlyphIcon(Glyph.Forbidden, null, tint = tint) }
    }
    RelatedLines(issue.blocking) { blocked ->
        RelatedLine(
            blocked.title,
            blocked.ref,
            issue.ref,
            onClick = { onOpen(blocked.ref) },
            relation = "Blocking",
        ) { GlyphIcon(Glyph.Forbidden, null, tint = colors.subtle) }
    }
    RelatedLines(issue.pulls) { pull ->
        RelatedLine(pull.title, pull.ref, issue.ref, onClick = { onOpen(pull.ref) }) {
            PullStateIcon(pull.state, "Linked pull request (${pull.state.name})")
        }
    }
}

/** 「Add」から変える関係 */
internal fun relationFacts(
    issue: Issue,
    state: IssueUiState,
    onPerform: (IssueAction) -> Unit,
): List<EditableFact> {
    fun issuesFact(
        glyph: Glyph,
        name: String,
        linked: List<RelatedIssue>,
        isSingle: Boolean = false,
        onSet: (RelatedIssue, Boolean) -> IssueAction,
    ): EditableFact {
        val pick =
            relationPick(
                linked,
                state.issueChoices,
                onFind = { onPerform(IssueAction.FindIssues(it)) },
                onSet = { item, isOn -> onPerform(onSet(item, isOn)) },
                isSingle,
            )
        return pickFact(
            glyph,
            name,
            hasLine = false,
            pick.takeIf { issue.canSetRelations },
            item = { IssueChoice(it, issue.ref, Modifier.weight(1f)) },
            hint = FIND_ITEM_HINT,
        )
    }
    return listOf(
        issuesFact(Glyph.ArrowUp, "Parent issue", listOfNotNull(issue.parent), isSingle = true) { parent, isOn ->
            IssueAction.SetParent(parent.takeIf { isOn })
        },
        issuesFact(Glyph.SubIssues, "Sub-issues", issue.subIssues) { child, isOn ->
            IssueAction.SetSubIssue(child, isOn)
        },
        issuesFact(Glyph.Forbidden, "Blocked by", issue.blockedBy) { blocker, isOn ->
            IssueAction.SetBlockedBy(blocker, isOn)
        },
        issuesFact(Glyph.Forbidden, "Blocking", issue.blocking) { blocked, isOn ->
            IssueAction.SetBlocking(blocked, isOn)
        },
        pullsFact(issue, state, onPerform),
    )
}

private fun pullsFact(
    issue: Issue,
    state: IssueUiState,
    onPerform: (IssueAction) -> Unit,
) = pickFact(
    Glyph.Merge,
    "Pull requests",
    hasLine = false,
    relationPick(
        issue.pulls,
        state.pullChoices,
        onFind = { onPerform(IssueAction.FindPulls(it)) },
        onSet = { pull, isOn -> onPerform(IssueAction.SetPull(pull, isOn)) },
        isFixed = { it.isLinkedByText },
    ).takeIf { issue.canSetPulls },
    item = { PullChoice(it, issue.ref, Modifier.weight(1f)) },
    hint = FIND_ITEM_HINT,
)
