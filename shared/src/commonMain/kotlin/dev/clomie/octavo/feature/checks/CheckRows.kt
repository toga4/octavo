package dev.clomie.octavo.feature.checks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.checks.Check
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.CheckNode
import dev.clomie.octavo.core.time.toAgoText
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** 実行中のチェック。前に終わるまでにかかった時間が分かれば、進み具合の棒を見せる */
@Composable
internal fun RunningItem(
    check: Check,
    previous: Duration?,
    now: Instant,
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
                .heightIn(min = 34.dp)
                .padding(horizontal = 12.dp),
    ) {
        GlyphIcon(Glyph.Running, "実行中", size = 14.dp, tint = colors.subtle, strokeWidth = 3f)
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

/** 折りたたんだ、結果ごとのまとまりの見出し */
@Composable
internal fun GroupHeader(
    label: String,
    count: Int,
    isOpen: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .background(colors.surface)
                .clickable(onClickLabel = if (isOpen) "たたむ" else "開く", role = Role.Button, onClick = onToggle)
                .heightIn(min = 34.dp)
                .padding(horizontal = 12.dp),
    ) {
        Text(label, style = OctavoTheme.type.label)
        Text("$count", style = OctavoTheme.type.meta, color = colors.subtle, modifier = Modifier.weight(1f))
        GlyphIcon(if (isOpen) Glyph.Down else Glyph.Next, null, size = 14.dp, tint = colors.subtle, strokeWidth = 2.4f)
    }
}

/** まとまりの中の、終わったチェック 1 つ */
@Composable
internal fun FinishedItem(
    check: Check,
    now: Instant,
    showsAge: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val (glyph, tint, description) =
        when (check.result) {
            CheckNode.Result.Failed -> Triple(Glyph.Close, colors.removed, "失敗")
            CheckNode.Result.Passed -> Triple(Glyph.Check, colors.added, "成功")
            CheckNode.Result.Skipped -> Triple(Glyph.Minus, colors.subtle, "スキップ")
            CheckNode.Result.Running -> Triple(Glyph.Running, colors.subtle, "実行中")
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .requiredRule(check.isRequired, tint)
                .heightIn(min = 27.dp)
                .padding(horizontal = 12.dp),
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
    }
}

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
            Count(Glyph.Close, failed, colors.removed, FontWeight.SemiBold, strokeWidth = 3.5f)
            Count(Glyph.Running, running, colors.subtle, FontWeight.Normal, strokeWidth = 3f)
            Count(Glyph.Check, passed, colors.added, FontWeight.Normal, strokeWidth = 3.5f)
        }
    }
}

@Composable
private fun Count(
    glyph: Glyph,
    count: Int,
    color: Color,
    weight: FontWeight,
    strokeWidth: Float,
) {
    // 数えたものが無ければ、色で目立たせない
    val tint = if (count == 0) OctavoTheme.colors.subtle else color
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphIcon(glyph, null, size = 11.dp, tint = tint, strokeWidth = strokeWidth)
        Text("$count", style = OctavoTheme.type.meta, color = tint, fontWeight = weight)
    }
}

/** 実行中のチェックの経過時間のために、[isTicking] の間は 1 秒ごとに時刻を進める */
@Composable
internal fun rememberNow(
    clock: Clock,
    isTicking: Boolean,
): State<Instant> =
    produceState(clock.now(), isTicking, clock) {
        value = clock.now()
        while (isTicking) {
            delay(1.seconds)
            value = clock.now()
        }
    }
