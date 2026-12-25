package dev.clomie.octavo.feature.issue

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.Avatar
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.issue.SubIssuesBar
import dev.clomie.octavo.core.label.LabelsLine
import dev.clomie.octavo.core.label.labelPick
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.PersonLabel
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickLine

/** 元の Issue・担当者・ラベル・親の Issue・つながっている PR。あるものだけを、線で区切って並べる。担当者とラベルは、選べるときにも並べる */
@Composable
internal fun IssueFacts(
    issue: Issue,
    state: IssueUiState,
    onPerform: (IssueAction) -> Unit,
    onOpen: (ItemRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val lines =
        buildList<@Composable () -> Unit> {
            issue.duplicateOf?.let { original ->
                add {
                    RelatedLine(original.title, original.ref, issue.ref, onClick = { onOpen(original.ref) }) {
                        GlyphIcon(Glyph.Forward, "元の Issue", tint = colors.subtle)
                        IssueStatusIcon(original.status)
                    }
                }
            }
            val assigneePick = assigneePick(issue, state.assigneeChoices, onPerform).takeIf { issue.canSetAssignees }
            if (issue.assignees.isNotEmpty() ||
                assigneePick != null
            ) {
                add { AssigneesLine(issue.assignees, assigneePick) }
            }
            val labelPick =
                labelPick(
                    issue.labels,
                    state.labelChoices,
                    onFind = { onPerform(IssueAction.FindLabels) },
                    onSet = { label, isOn -> onPerform(IssueAction.SetLabel(label, isOn)) },
                ).takeIf { issue.canSetLabels }
            if (issue.labels.isNotEmpty() || labelPick != null) add { LabelsLine(issue.labels, labelPick) }
            issue.parent?.let { parent ->
                add {
                    RelatedLine(parent.title, parent.ref, issue.ref, onClick = { onOpen(parent.ref) }) {
                        GlyphIcon(Glyph.ArrowUp, "親の Issue", tint = colors.subtle)
                    }
                }
            }
            issue.pulls.forEach { pull ->
                add {
                    RelatedLine(pull.title, pull.ref, issue.ref, onClick = { onOpen(pull.ref) }) {
                        val description = "つながっている PR (${pull.state.name})"
                        GlyphIcon(pull.state.glyph, description, tint = pull.state.color(colors), strokeWidth = 2.2f)
                    }
                }
            }
        }
    if (lines.isEmpty()) return
    Column(modifier) {
        HorizontalDivider(color = colors.line)
        lines.forEach { line ->
            line()
            HorizontalDivider(color = colors.line)
        }
    }
}

private fun assigneePick(
    issue: Issue,
    choices: Choices<Assignee>,
    onPerform: (IssueAction) -> Unit,
): Pick<Assignee> =
    Pick(
        picked = issue.assignees,
        choices = choices,
        onFind = { onPerform(IssueAction.FindAssignees(it)) },
        onPick = { person ->
            onPerform(IssueAction.SetAssignee(person, isOn = issue.assignees.none { it.id == person.id }))
        },
    )

@Composable
private fun RowScope.AssigneeChoice(assignee: Assignee) {
    Avatar(assignee.actor, size = 22.dp)
    PersonLabel(assignee.actor, assignee.name, Modifier.weight(1f))
}

@Composable
private fun AssigneesLine(
    assignees: List<Assignee>,
    pick: Pick<Assignee>?,
) {
    PickLine(pick, label = "担当者を選ぶ", hint = "名前", item = { AssigneeChoice(it) }) { button ->
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = LineHeight).padding(vertical = 6.dp),
        ) {
            GlyphIcon(Glyph.Person, "担当者", tint = OctavoTheme.colors.subtle)
            assignees.forEach { assignee ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(assignee.actor, size = 20.dp)
                    Text(assignee.actor.name, style = OctavoTheme.type.body.copy(fontWeight = FontWeight.Medium))
                }
            }
            // 押せる範囲を広げたまま、行の高さを抑える
            Box(Modifier.height(20.dp).wrapContentHeight(unbounded = true)) { button() }
        }
    }
}

/** 別の Issue か PR の題名と番号。[current] と違うリポジトリなら、その名前も見せる */
@Composable
private fun RelatedLine(
    title: String,
    ref: ItemRef,
    current: ItemRef,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = LineHeight,
    gap: Dp = 11.dp,
    titleColor: Color = OctavoTheme.colors.text,
    icon: @Composable () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = minHeight)
                .then(modifier),
    ) {
        icon()
        Text(
            title,
            style = OctavoTheme.type.body,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            ref.shortNameFrom(current),
            style = OctavoTheme.type.body.copy(fontSize = 12.sp),
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
        )
    }
}

private fun ItemRef.shortNameFrom(current: ItemRef): String =
    when {
        !owner.equals(current.owner, ignoreCase = true) -> "$owner/$repo#$number"
        !repo.equals(current.repo, ignoreCase = true) -> "$repo#$number"
        else -> "#$number"
    }

/** sub-issue の進み具合と一覧。進み具合の行を押すと、一覧を畳む */
@Composable
internal fun SubIssues(
    issue: Issue,
    onOpen: (ItemRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    var isOpen by rememberSaveable { mutableStateOf(true) }
    Column(modifier) {
        HorizontalDivider(color = colors.line)
        SubIssuesProgress(
            closed = issue.subIssues.count { it.status.isClosed },
            total = issue.subIssues.size,
            isOpen = isOpen,
            onToggle = { isOpen = !isOpen },
        )
        if (isOpen) {
            issue.subIssues.forEach { child ->
                RelatedLine(
                    title = child.title,
                    ref = child.ref,
                    current = issue.ref,
                    onClick = { onOpen(child.ref) },
                    modifier = Modifier.padding(start = 27.dp),
                    minHeight = 32.dp,
                    gap = 8.dp,
                    titleColor = if (child.status.isClosed) colors.faint else colors.text,
                ) { IssueStatusIcon(child.status) }
            }
        }
    }
}

@Composable
private fun SubIssuesProgress(
    closed: Int,
    total: Int,
    isOpen: Boolean,
    onToggle: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onToggle)
                .heightIn(min = LineHeight)
                .semantics { stateDescription = if (isOpen) "開いている" else "閉じている" },
    ) {
        GlyphIcon(Glyph.SubIssues, "sub-issue", tint = colors.subtle)
        SubIssuesBar(closed, total, thickness = 6.dp, Modifier.weight(1f))
        Text(
            "$closed/$total",
            style = OctavoTheme.type.body.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
        )
        GlyphIcon(
            if (isOpen) Glyph.Down else Glyph.Next,
            null,
            size = 13.dp,
            tint = colors.subtle,
            strokeWidth = 2.6f,
        )
    }
}

private val LineHeight = 35.dp
