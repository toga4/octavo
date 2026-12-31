package dev.clomie.octavo.feature.run

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.actions.Gate
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.OutlinedPillButton
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.TextBox
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toLeftText
import kotlin.time.Instant

/** 公開を待っている environment を並べ、コメントを付けて承認するか却下する。利用者が承認できなければ、待っているものだけを見せる */
@Composable
internal fun GatePanel(
    gates: List<Gate>,
    now: Instant,
    canSend: Boolean,
    onReview: (RunAction.Review) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reviewable = gates.filter { it.canReview }.map { it.environmentId }.toSet()
    var chosen by remember { mutableStateOf(reviewable) }
    val comment = rememberTextFieldState()

    fun review(isApproved: Boolean) = onReview(RunAction.Review(chosen, isApproved, "${comment.text}".trim()))
    Column(modifier.background(OctavoTheme.colors.surface)) {
        HorizontalDivider(color = OctavoTheme.colors.line)
        Column(
            verticalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.padding(start = ScreenEdge, top = 9.dp, end = ScreenEdge, bottom = 14.dp),
        ) {
            gates.forEach { gate ->
                val id = gate.environmentId
                GateRow(
                    gate,
                    now,
                    // 1 つしか無ければ、選ばせない
                    isChosen = (id in chosen).takeIf { gate.canReview && reviewable.size > 1 },
                    onToggle = { chosen = if (id in chosen) chosen - id else chosen + id },
                )
            }
            if (reviewable.isNotEmpty()) {
                TextBox(
                    comment,
                    label = "Comment",
                    hint = "Comment (optional)",
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
                )
                val isEnabled = canSend && chosen.isNotEmpty()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedPillButton(
                        { review(isApproved = false) },
                        Modifier.weight(1f),
                        isEnabled,
                        contentPadding = 8.dp,
                    ) {
                        GlyphIcon(Glyph.Close, null, size = 14.dp, strokeWidth = 3f)
                        Text("Reject")
                    }
                    PillButton(
                        onClick = { review(isApproved = true) },
                        modifier = Modifier.weight(2f),
                        enabled = isEnabled,
                        color = OctavoTheme.colors.added,
                    ) {
                        GlyphIcon(Glyph.Check, null, size = 15.dp, strokeWidth = 3f)
                        Text("Approve")
                    }
                }
            }
        }
    }
}

/** 待っている environment 1 つ。[isChosen] が null でなければ、押して選ぶ */
@Composable
private fun GateRow(
    gate: Gate,
    now: Instant,
    isChosen: Boolean?,
    onToggle: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val toggle =
        if (isChosen == null) {
            Modifier
        } else {
            Modifier.toggleable(isChosen, role = Role.Checkbox) { onToggle() }.heightIn(min = 34.dp)
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = toggle.fillMaxWidth(),
    ) {
        GlyphIcon(Glyph.Clock, null, size = 15.dp, tint = colors.accent, strokeWidth = 2.4f)
        Text(
            buildAnnotatedString {
                append("Deploy to ")
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(gate.environment) }
            },
            style = OctavoTheme.type.body,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
            modifier = Modifier.weight(1f),
        )
        val left = gate.opensAt?.takeIf { it > now }?.toLeftText(now, LocalDatePattern.current)
        val others = gate.reviewers.joinToString().takeIf { it.isNotEmpty() && !gate.canReview }
        Text(
            listOfNotNull(others?.let { "Waiting for $it" }, left).joinToString(" · "),
            style = OctavoTheme.type.meta,
            color = colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 180.dp),
        )
        if (isChosen != null) CheckMark(isChosen)
    }
}
