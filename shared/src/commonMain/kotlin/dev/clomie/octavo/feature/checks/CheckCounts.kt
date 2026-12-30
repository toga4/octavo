package dev.clomie.octavo.feature.checks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import dev.clomie.octavo.core.design.FoldMark
import dev.clomie.octavo.core.design.FoldMarkSize
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.HeldRun

/** 失敗・取り消し・実行中・成功の割合を示す帯 */
@Composable
internal fun StatusBand(
    failed: Int,
    cancelled: Int,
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
                    .padding(horizontal = ScreenEdge)
                    .semantics(mergeDescendants = true) {
                        contentDescription =
                            "$failed failed, $cancelled cancelled, $running in progress, $passed passed"
                    },
        ) {
            listOf(failed to colors.removed, cancelled to colors.subtle, running to colors.line, passed to colors.added)
                .filter { (count, _) -> count > 0 }
                .forEach { (count, color) -> Box(Modifier.weight(count.toFloat()).height(5.dp).background(color)) }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxWidth().padding(start = ScreenEdge, end = ScreenEdge, top = 6.dp, bottom = 8.dp),
        ) {
            Count(Glyph.Close, "Failure", failed, colors.removed, FontWeight.SemiBold, strokeWidth = 3.5f)
            if (cancelled > 0) CancelledCount(cancelled)
            Count(Glyph.Running, "In progress", running, colors.subtle, FontWeight.Normal, strokeWidth = 3f)
            Count(Glyph.Check, "Success", passed, colors.added, FontWeight.Normal, strokeWidth = 3.5f)
        }
    }
}

@Composable
private fun CancelledCount(count: Int) =
    Count(Glyph.SlashedCircle, "Cancelled", count, OctavoTheme.colors.subtle, FontWeight.Normal, strokeWidth = 2.8f)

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
        workflow.name ?: "Other checks",
        isOpen,
        onToggle.takeIf { workflow.finished.isNotEmpty() },
        modifier,
    ) {
        if (workflow.failed.isNotEmpty()) {
            Count(Glyph.Close, "Failure", workflow.failed.size, colors.removed, FontWeight.SemiBold, strokeWidth = 3.5f)
        }
        if (workflow.cancelled.isNotEmpty()) CancelledCount(workflow.cancelled.size)
        if (workflow.running.isNotEmpty()) {
            Count(
                Glyph.Running,
                "In progress",
                workflow.running.size,
                colors.subtle,
                FontWeight.Normal,
                strokeWidth = 3f,
            )
        }
        if (workflow.passed.isNotEmpty()) {
            Count(Glyph.Check, "Success", workflow.passed.size, colors.added, FontWeight.Normal, strokeWidth = 3.5f)
        }
        if (workflow.skipped.isNotEmpty()) {
            Count(Glyph.Minus, "Skipped", workflow.skipped.size, colors.subtle, FontWeight.Normal, strokeWidth = 3f)
        }
    }
}

/** 承認を待っているワークフロー */
@Composable
internal fun HeldHeader(
    run: HeldRun,
    modifier: Modifier = Modifier,
) = GroupHeader(run.workflow, isOpen = false, onToggle = null, modifier) {
    val color = OctavoTheme.colors.accent
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphIcon(Glyph.Clock, null, size = 12.dp, tint = color, strokeWidth = 2.6f)
        Text("Awaiting approval", style = OctavoTheme.type.meta.copy(fontWeight = FontWeight.SemiBold), color = color)
    }
}

/** やり直す前の結果の数 */
@Composable
internal fun SupersededHeader(
    count: Int,
    isOpen: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) = GroupHeader("Older results", isOpen, onToggle, modifier) {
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
    val action = if (isOpen) "Collapse" else "Expand"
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
                .padding(horizontal = ScreenEdge),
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
        if (onToggle == null) Spacer(Modifier.size(FoldMarkSize)) else FoldMark(isOpen)
    }
}
