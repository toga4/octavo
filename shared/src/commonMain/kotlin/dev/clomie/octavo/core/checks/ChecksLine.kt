package dev.clomie.octavo.core.checks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.FactLabel
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.CheckSummary

/**
 * CI の結果を 1 行で見せる。
 *
 * 失敗したチェックの名前を [failure] の色で並べ、右に、承認を待っている数・取り消した数・動いている数・成功した数を置く。
 * 失敗が無ければ、名前の代わりに、承認を待っていることを文で見せる。
 */
@Composable
fun ChecksLine(
    checks: CheckSummary,
    /** 左のアイコンの色 */
    tint: Color,
    failure: Color,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    Row(
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 35.dp)
                .semantics(mergeDescendants = true) {},
    ) {
        FactLabel(Glyph.Passed, "Checks", showsName = true, tint = tint)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            checks.failed.take(MAX_FAILED).forEach { name ->
                IconAndText(
                    Glyph.Close,
                    name,
                    failure,
                    type.body.copy(fontWeight = FontWeight.SemiBold),
                    11.dp,
                    3.5f,
                    Modifier.weight(1f, fill = false),
                )
            }
            if (checks.failed.size > MAX_FAILED) {
                Text("+${checks.failed.size - MAX_FAILED}", style = type.body, color = colors.subtle, maxLines = 1)
            }
            if (checks.held > 0 && checks.failed.isEmpty()) {
                IconAndText(
                    Glyph.Clock,
                    "${checks.held} awaiting approval",
                    colors.accent,
                    type.body.copy(fontWeight = FontWeight.SemiBold),
                    12.dp,
                    2.6f,
                    Modifier.weight(1f, fill = false),
                )
            }
        }
        val count = type.body.copy(fontSize = 12.sp)
        if (checks.held > 0 && checks.failed.isNotEmpty()) {
            IconAndText(Glyph.Clock, "${checks.held}", colors.accent, count, 12.dp, 2.6f)
        }
        if (checks.cancelled > 0) {
            IconAndText(Glyph.SlashedCircle, "${checks.cancelled}", colors.subtle, count, 12.dp, 2.8f)
        }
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

private const val MAX_FAILED = 2
