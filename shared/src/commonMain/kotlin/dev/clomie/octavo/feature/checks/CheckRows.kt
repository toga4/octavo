package dev.clomie.octavo.feature.checks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.checks.Check
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.NextMark
import dev.clomie.octavo.core.design.NextMarkSize
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.time.toAgoText
import dev.clomie.octavo.core.time.toClockText
import kotlin.time.Duration
import kotlin.time.Instant

/** 実行中のチェック。前に終わるまでにかかった時間が分かれば、進み具合の棒を見せる */
@Composable
internal fun RunningItem(
    check: Check,
    previous: Duration?,
    now: Instant,
    onOpenLog: (Check) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val elapsed = check.startedAt?.let { now - it }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .requiredRule(check.isRequired, colors.subtle)
                .opensLog(check, onOpenLog)
                .heightIn(min = 34.dp)
                .padding(horizontal = ScreenEdge),
    ) {
        GlyphIcon(Glyph.Running, "In progress", size = 14.dp, tint = colors.subtle, strokeWidth = 3f)
        Text(
            check.name,
            style = OctavoTheme.type.item,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 220.dp),
        )
        if (elapsed != null && previous != null) {
            ProgressBar(progressOf(elapsed, previous), Modifier.weight(1f))
        } else {
            Box(Modifier.weight(1f))
        }
        Text(elapsed?.toClockText().orEmpty(), style = OctavoTheme.type.meta, color = colors.subtle)
        LogMark(check)
    }
}

@Composable
private fun ProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Box(modifier.height(3.dp).background(colors.line, RoundedCornerShape(2.dp))) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(colors.subtle, RoundedCornerShape(2.dp)))
    }
}

/** まとまりの中の、終わったチェック 1 つ */
@Composable
internal fun FinishedItem(
    check: Check,
    now: Instant,
    showsAge: Boolean,
    onOpenLog: (Check) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val (glyph, tint, description) =
        when (check.result) {
            CheckNode.Result.Failed -> Triple(Glyph.Close, colors.removed, "Failure")
            CheckNode.Result.Passed -> Triple(Glyph.Check, colors.added, "Success")
            CheckNode.Result.Skipped -> Triple(Glyph.Minus, colors.subtle, "Skipped")
            CheckNode.Result.Running -> Triple(Glyph.Running, colors.subtle, "In progress")
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .requiredRule(check.isRequired, tint)
                .opensLog(check, onOpenLog)
                .heightIn(min = 27.dp)
                .padding(horizontal = ScreenEdge),
    ) {
        GlyphIcon(glyph, description, size = 13.dp, tint = tint, strokeWidth = 3f)
        Text(
            check.name,
            style = OctavoTheme.type.body,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        // 実行しなかったチェックの所要時間は、意味が無い
        val time =
            when {
                check.result == CheckNode.Result.Skipped -> null
                showsAge -> check.startedAt?.let { (now - it).toAgoText() }
                else -> check.duration?.toClockText()
            }
        Text(time.orEmpty(), style = OctavoTheme.type.meta, color = colors.subtle)
        LogMark(check)
    }
}

/**
 * 実行中のチェックの進み具合を、0 から [MAX_PROGRESS] までの割合で表す。
 *
 * 前回より長くかかっているときも、終わった印にならないように、[MAX_PROGRESS] で止める。
 */
internal fun progressOf(
    elapsed: Duration,
    previous: Duration,
): Float {
    if (previous <= Duration.ZERO) return 0f
    return (elapsed / previous).toFloat().coerceIn(0f, MAX_PROGRESS)
}

private const val MAX_PROGRESS = 0.95f

/** 押すと、[check] のログを開く */
internal fun Modifier.opensLog(
    check: Check,
    onOpenLog: (Check) -> Unit,
) = clickable(enabled = check.hasPage, onClickLabel = "View logs", role = Role.Button) { onOpenLog(check) }

/** [opensLog] の行の右端に置く印。ログの無いチェックでも、時間の位置をそろえる */
@Composable
internal fun LogMark(check: Check) = if (check.hasPage) NextMark() else Spacer(Modifier.size(NextMarkSize))
