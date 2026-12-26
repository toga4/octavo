package dev.clomie.octavo.feature.checks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text

/** 失敗・実行中・成功の割合を示す帯 */
@Composable
internal fun StatusBand(
    failed: Int,
    running: Int,
    passed: Int,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Column(modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "失敗 $failed、実行中 $running、成功 $passed" },
        ) {
            listOf(failed to colors.removed, running to colors.line, passed to colors.added)
                .filter { (count, _) -> count > 0 }
                .forEach { (count, color) -> Box(Modifier.weight(count.toFloat()).height(5.dp).background(color)) }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        ) {
            Count(Glyph.Close, "失敗", failed, colors.removed, FontWeight.SemiBold, strokeWidth = 3.5f)
            Count(Glyph.Running, "実行中", running, colors.subtle, FontWeight.Normal, strokeWidth = 3f)
            Count(Glyph.Check, "成功", passed, colors.added, FontWeight.Normal, strokeWidth = 3.5f)
        }
    }
}

@Composable
private fun Count(
    glyph: Glyph,
    description: String,
    count: Int,
    color: Color,
    weight: FontWeight,
    strokeWidth: Float,
) {
    // 数えたものが無ければ、色で目立たせない
    val tint = if (count == 0) OctavoTheme.colors.subtle else color
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphIcon(glyph, description, size = 11.dp, tint = tint, strokeWidth = strokeWidth)
        Text("$count", style = OctavoTheme.type.meta.copy(fontWeight = weight), color = tint)
    }
}

/** ワークフローの名前と、結果ごとの数。押すと、成功とスキップを見せるか隠す */
@Composable
internal fun WorkflowHeader(
    workflow: WorkflowChecks,
    isOpen: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    GroupHeader(
        workflow.name ?: "そのほか",
        isOpen,
        onToggle.takeIf { workflow.finished.isNotEmpty() },
        modifier,
    ) {
        if (workflow.failed.isNotEmpty()) {
            Count(Glyph.Close, "失敗", workflow.failed.size, colors.removed, FontWeight.SemiBold, strokeWidth = 3.5f)
        }
        if (workflow.running.isNotEmpty()) {
            Count(Glyph.Running, "実行中", workflow.running.size, colors.subtle, FontWeight.Normal, strokeWidth = 3f)
        }
        if (workflow.passed.isNotEmpty()) {
            Count(Glyph.Check, "成功", workflow.passed.size, colors.added, FontWeight.Normal, strokeWidth = 3.5f)
        }
        if (workflow.skipped.isNotEmpty()) {
            Count(Glyph.Minus, "スキップ", workflow.skipped.size, colors.subtle, FontWeight.Normal, strokeWidth = 3f)
        }
    }
}

/** やり直す前の結果の数 */
@Composable
internal fun SupersededHeader(
    count: Int,
    isOpen: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) = GroupHeader("古い結果", isOpen, onToggle, modifier) {
    Text("$count", style = OctavoTheme.type.meta, color = OctavoTheme.colors.subtle)
}

/** まとまりの見出し。隠しているものが無ければ、[onToggle] は null */
@Composable
private fun GroupHeader(
    label: String,
    isOpen: Boolean,
    onToggle: (() -> Unit)?,
    modifier: Modifier = Modifier,
    counts: @Composable RowScope.() -> Unit,
) {
    val colors = OctavoTheme.colors
    val action = if (isOpen) "たたむ" else "開く"
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .background(colors.surface)
                .then(
                    if (onToggle == null) {
                        Modifier
                    } else {
                        Modifier.clickable(onClickLabel = action, role = Role.Button, onClick = onToggle)
                    },
                ).heightIn(min = 34.dp)
                .padding(horizontal = 12.dp),
    ) {
        Text(
            label,
            style = OctavoTheme.type.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        counts()
        // 開けない見出しでも、数の位置をそろえる
        Box(Modifier.size(14.dp)) {
            if (onToggle != null) {
                val glyph = if (isOpen) Glyph.Down else Glyph.Next
                GlyphIcon(glyph, null, size = 14.dp, tint = colors.subtle, strokeWidth = 2.4f)
            }
        }
    }
}
