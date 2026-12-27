package dev.clomie.octavo.feature.issue

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.attribute.attributeFacts
import dev.clomie.octavo.core.design.FactPanel
import dev.clomie.octavo.core.design.FoldMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.issue.SubIssuesBar
import dev.clomie.octavo.core.pick.AddFactLine
import dev.clomie.octavo.core.pick.PickFactLines
import dev.clomie.octavo.core.pick.isNotBlank
import dev.clomie.octavo.core.pick.rememberFactAdding
import dev.clomie.octavo.core.reference.RelatedLine

/** 元の Issue・担当者やラベルなどの属性・親の Issue・つながっている PR。あるものだけを並べる */
@Composable
internal fun IssueFacts(
    issue: Issue,
    state: IssueUiState,
    onPerform: (IssueAction) -> Unit,
    onOpen: (ItemRef) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val facts =
        attributeFacts(issue.attributes, state.attributeChoices, onPerform = { onPerform(IssueAction.Attribute(it)) })
    val hasRelated = listOfNotNull(issue.duplicateOf, issue.parent).isNotEmpty() || issue.pulls.isNotEmpty()
    if (!hasRelated && !facts.isNotBlank()) return
    val adding = rememberFactAdding()
    FactPanel(modifier) {
        issue.duplicateOf?.let { original ->
            RelatedLine(original.title, original.ref, issue.ref, onClick = { onOpen(original.ref) }) {
                GlyphIcon(Glyph.Forward, "Original issue", tint = colors.subtle)
                IssueStatusIcon(original.status)
            }
        }
        PickFactLines(facts, adding)
        issue.parent?.let { parent ->
            RelatedLine(parent.title, parent.ref, issue.ref, onClick = { onOpen(parent.ref) }) {
                GlyphIcon(Glyph.ArrowUp, "Parent issue", tint = colors.subtle)
            }
        }
        issue.pulls.forEach { pull ->
            RelatedLine(pull.title, pull.ref, issue.ref, onClick = { onOpen(pull.ref) }) {
                val description = "Linked pull request (${pull.state.name})"
                GlyphIcon(pull.state.glyph, description, tint = pull.state.color(colors), strokeWidth = 2.2f)
            }
        }
        AddFactLine(facts, adding)
    }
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
                .semantics { stateDescription = if (isOpen) "Expanded" else "Collapsed" },
    ) {
        GlyphIcon(Glyph.SubIssues, "sub-issue", tint = colors.subtle)
        SubIssuesBar(closed, total, thickness = 6.dp, Modifier.weight(1f))
        Text(
            "$closed/$total",
            style = OctavoTheme.type.body.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
        )
        FoldMark(isOpen)
    }
}

private val LineHeight = 35.dp
