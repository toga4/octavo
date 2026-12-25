package dev.clomie.octavo.feature.run

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.actions.Job
import dev.clomie.octavo.core.actions.RunState
import dev.clomie.octavo.core.actions.elapsed
import dev.clomie.octavo.core.actions.look
import dev.clomie.octavo.core.checks.CausePlaceLabel
import dev.clomie.octavo.core.checks.CauseState
import dev.clomie.octavo.core.checks.CauseView
import dev.clomie.octavo.core.checks.FailureButton
import dev.clomie.octavo.core.checks.HandMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerOnFirstLine
import dev.clomie.octavo.core.time.toClockText
import kotlin.time.Instant

/** ジョブ 1 つ。名前の下の棒は、実行全体の時間の中で、いつ動いていたかを示す。[detail] は、失敗したジョブの原因などを続ける */
@Composable
internal fun JobItem(
    run: Run,
    job: Job,
    now: Instant,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    /** 公開するために待っている environment の名前 */
    waitsFor: String? = null,
    detail: @Composable () -> Unit,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    val look = job.state.look(colors)
    Column(modifier) {
        Column(
            Modifier
                .clickable(onClickLabel = "ログを開く", role = Role.Button, onClick = onOpen)
                .padding(horizontal = 12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().heightIn(min = 34.dp),
            ) {
                GlyphIcon(look.glyph, look.label, size = 14.dp, tint = look.color, strokeWidth = 3f)
                JobName(job, note = waitsFor ?: job.currentStep?.name, Modifier.weight(1f))
                Text(job.elapsed(now)?.toClockText().orEmpty(), style = type.meta, color = colors.subtle)
                GlyphIcon(Glyph.Next, null, size = 12.dp, tint = colors.subtle, strokeWidth = 2.6f)
            }
            TimeBar(run.spanOf(job, now), look.color, Modifier.padding(start = 22.dp, bottom = 8.dp))
        }
        detail()
        HorizontalDivider(color = colors.line)
    }
}

/** ジョブの名前と、動いているステップの名前のような [note]。名前は省かず、[note] を省く */
@Composable
private fun JobName(
    job: Job,
    note: String?,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val type = OctavoTheme.type
    val hasRun = job.state != RunState.Skipped && job.state != RunState.Queued
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Text(
            job.name,
            style = type.item.copy(fontWeight = FontWeight.SemiBold),
            color = if (hasRun) colors.text else colors.subtle,
        )
        if (note != null) {
            Text(note, style = type.meta, color = colors.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 実行全体の時間を 1 としたときの、始まりと終わり */
internal data class TimeSpan(
    val start: Float,
    val end: Float,
)

/** [job] が動いていた範囲。この回で動いていなければ null */
internal fun Run.spanOf(
    job: Job,
    now: Instant,
): TimeSpan? {
    val ran = ran
    if (job !in ran) return null
    val first = ran.mapNotNull { it.startedAt }.min()
    val last = ran.maxOf { it.completedAt ?: now }
    val total = (last - first).inWholeMilliseconds.coerceAtLeast(1).toFloat()

    fun place(time: Instant) = ((time - first).inWholeMilliseconds / total).coerceIn(0f, 1f)
    return TimeSpan(place(job.startedAt ?: first), place(job.completedAt ?: now))
}

@Composable
private fun TimeBar(
    span: TimeSpan?,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val shape = CircleShape
    Row(
        modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(OctavoTheme.colors.surface, shape)
            .drawBehind {
                if (span != null) {
                    // すぐに終わったジョブも、棒が見えるようにする
                    val width = ((span.end - span.start) * size.width).coerceAtLeast(size.height)
                    val left = (span.start * size.width).coerceAtMost(size.width - width)
                    drawRoundRect(color, Offset(left, 0f), Size(width, size.height), CornerRadius(size.height / 2))
                }
            },
    ) {}
}

/** 失敗したジョブの原因と、その場所・再実行・Claude に渡す印 */
@Composable
internal fun FailureDetail(
    state: RunUiState,
    job: Job,
    onPerform: (RunAction) -> Unit,
    onOpen: (RunPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 画面に出たジョブだけ、原因を読む
    val currentPerform by rememberUpdatedState(onPerform)
    LaunchedEffect(job.ref) { currentPerform(RunAction.Show(job)) }
    val cause = state.causeOf(job)
    Column(modifier.padding(start = 34.dp, end = 12.dp, bottom = 2.dp)) {
        CauseView(cause, onRetry = { onPerform(RunAction.Retry(job)) })
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.offset(x = 10.dp)) {
            val place = (cause as? CauseState.Found)?.cause?.place
            val page = place?.let(state::pageOf)
            CausePlaceLabel(place, page?.let { { onOpen(it) } }, Modifier.weight(1f).offset(x = (-10).dp))
            FailureButton(
                Glyph.Reload,
                "このジョブを再実行",
                enabled = state.run?.canRerun == true && !state.progress.isChanging,
                onClick = { onPerform(RunAction.RerunJob(job)) },
            )
            HandMark(job.ref.id in state.selected, onToggle = { onPerform(RunAction.Select(job)) })
        }
    }
}

/** 一覧の区切りの見出し */
@Composable
internal fun ListHeading(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Column(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .heightIn(min = 32.dp)
                    .padding(horizontal = 12.dp),
        ) {
            Text(label, style = OctavoTheme.type.label)
            Text("$count", style = OctavoTheme.type.body, color = colors.subtle)
        }
        HorizontalDivider(color = colors.line)
    }
}

@Composable
internal fun NoticeItem(
    notice: RunNotice,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Column(modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            GlyphIcon(
                Glyph.Warning,
                null,
                Modifier.centerOnFirstLine(OctavoTheme.type.body, 14.dp),
                size = 14.dp,
                tint = colors.subtle,
                strokeWidth = 2.2f,
            )
            Column {
                Text(notice.message, style = OctavoTheme.type.body)
                Text(notice.jobs.joinToString("、"), style = OctavoTheme.type.meta, color = colors.subtle)
            }
        }
        HorizontalDivider(color = colors.line)
    }
}
