package dev.clomie.octavo.feature.issue

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.IdentityLine
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateBadge
import dev.clomie.octavo.core.design.StateChoice
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.look
import dev.clomie.octavo.core.item.ItemMarks
import dev.clomie.octavo.core.pick.MeasuredBox
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu
import dev.clomie.octavo.core.relation.FIND_ITEM_HINT
import dev.clomie.octavo.core.relation.IssueChoice
import kotlin.time.Instant

/** 題名の下の、状態・作った人・日時の行。Duplicate を選ぶと、行の下に、元の Issue を選ぶ一覧を開く */
@Composable
internal fun StatusLine(
    issue: Issue,
    state: IssueUiState,
    now: Instant,
    onPerform: (IssueAction) -> Unit,
) {
    // 選ぶまでは、状態を変えない
    var duplicate by remember { mutableStateOf<IssueStatus?>(null) }
    MeasuredBox { width ->
        IdentityLine(issue.body.author, issue.body.createdAt, now, marks = { ItemMarks(issue.controls) }) {
            IssueStatusBadge(
                issue,
                state.progress.isChanging,
                onChange = {
                    if (it.isDuplicate && it != issue.status) duplicate = it else onPerform(IssueAction.SetStatus(it))
                },
            )
        }
        PickMenu(
            isOpen = duplicate != null,
            Pick(
                picked = emptyList(),
                choices = state.issueChoices,
                onFind = { onPerform(IssueAction.FindIssues(it)) },
                onPick = { original ->
                    duplicate?.let { onPerform(IssueAction.SetStatus(it, original)) }
                    duplicate = null
                },
            ),
            hint = FIND_ITEM_HINT,
            width,
            onClose = { duplicate = null },
        ) { IssueChoice(it, issue.ref, Modifier.weight(1f)) }
    }
}

/** 今の状態。押すと、開いたままの状態と、閉じる状態を、線で分けて並べる */
@Composable
private fun IssueStatusBadge(
    issue: Issue,
    isChanging: Boolean,
    onChange: (IssueStatus) -> Unit,
) {
    val colors = OctavoTheme.colors
    val look = issue.status.look(colors)
    // 灰色の状態だけは、文字の色との差を保つために、背景の上の色より暗くする
    val isGray = look.color == colors.subtle
    val firstClosed = issue.statusChoices.firstOrNull { it.isClosed }
    StateBadge(
        look = look,
        background = if (isGray) colors.line else look.color,
        contentColor = if (isGray) colors.text else colors.background,
        choices =
            issue.statusChoices.map {
                StateChoice(
                    value = it,
                    look = it.look(colors),
                    isCurrent = it == issue.status,
                    startsGroup = it == firstClosed && it != issue.statusChoices.first(),
                    opensMore = it.isDuplicate,
                )
            },
        isChanging = isChanging,
        onChange = onChange,
    )
}
