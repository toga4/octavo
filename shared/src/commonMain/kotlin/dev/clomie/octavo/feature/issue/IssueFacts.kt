package dev.clomie.octavo.feature.issue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.issue.look
import dev.clomie.octavo.core.label.LabelsLine

/** 担当者・ラベル・親の Issue・つながっている PR。あるものだけを、線で区切って並べる */
@Composable
internal fun IssueFacts(
    issue: Issue,
    onOpenIssue: (IssueRef) -> Unit,
    onOpenPull: (PullRequestRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val lines =
        buildList<@Composable () -> Unit> {
            if (issue.assignees.isNotEmpty()) add { AssigneesLine(issue.assignees) }
            if (issue.labels.isNotEmpty()) add { LabelsLine(issue.labels) }
            issue.parent?.let { parent ->
                add {
                    RelatedLine(parent.title, parent.ref, issue.ref, onClick = { onOpenIssue(parent.ref) }) {
                        GlyphIcon(Glyph.ArrowUp, "親の Issue", tint = colors.subtle)
                    }
                }
            }
            issue.pulls.forEach { pull ->
                add {
                    RelatedLine(pull.title, pull.ref, issue.ref, onClick = { onOpenPull(pull.ref) }) {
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

@Composable
private fun AssigneesLine(assignees: List<Actor>) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = LineHeight).padding(vertical = 6.dp),
    ) {
        GlyphIcon(Glyph.Person, "担当者", tint = OctavoTheme.colors.subtle)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            assignees.forEach { assignee ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(assignee, size = 20.dp)
                    Text(assignee.name, style = OctavoTheme.type.body.copy(fontWeight = FontWeight.Medium))
                }
            }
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
    onOpenIssue: (IssueRef) -> Unit,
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
                val look = child.status.look(colors)
                RelatedLine(
                    title = child.title,
                    ref = child.ref,
                    current = issue.ref,
                    onClick = { onOpenIssue(child.ref) },
                    modifier = Modifier.padding(start = 27.dp),
                    minHeight = 32.dp,
                    gap = 8.dp,
                    titleColor = if (child.status.isClosed) colors.subtle else colors.text,
                ) { GlyphIcon(look.glyph, look.label, size = 15.dp, tint = look.color, strokeWidth = 2.2f) }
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
        Box(
            Modifier
                .weight(1f)
                .height(6.dp)
                .clip(CircleShape)
                .background(colors.raised),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(closed / total.toFloat())
                    .height(6.dp)
                    .background(colors.type),
            )
        }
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
