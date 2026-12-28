package dev.clomie.octavo.core.checks

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.CheckSummary

/** CI の結果を、1 つのアイコンで見せる */
@Composable
fun ChecksIcon(
    checks: CheckSummary,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val state =
        when {
            checks.failed.isNotEmpty() -> RunState.Failed
            checks.running > 0 -> RunState.Running
            checks.cancelled > 0 -> RunState.Cancelled
            checks.passed > 0 -> RunState.Passed
            else -> null
        }
    val look = state?.look(colors)
    // 読んでいないチェックが失敗しているかもしれないため、成功の色にしない
    val isUnsure = state == RunState.Passed && checks.isPartial
    GlyphIcon(
        look?.glyph ?: Glyph.Minus,
        if (isUnsure) "Checks: some not read" else "Checks: ${look?.label ?: "none"}",
        modifier,
        size = 12.dp,
        tint = look?.color?.takeUnless { isUnsure } ?: colors.subtle,
        strokeWidth = 3.4f,
    )
}
