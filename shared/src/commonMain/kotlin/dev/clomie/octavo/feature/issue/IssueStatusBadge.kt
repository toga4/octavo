package dev.clomie.octavo.feature.issue

import androidx.compose.runtime.Composable
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateBadge
import dev.clomie.octavo.core.design.StateChoice
import dev.clomie.octavo.core.issue.IssueStatus
import dev.clomie.octavo.core.issue.look

/** 今の状態。押すと、開いたままの状態と、閉じる状態を、線で分けて並べる */
@Composable
internal fun IssueStatusBadge(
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
                )
            },
        isChanging = isChanging,
        onChange = onChange,
    )
}
