package dev.clomie.octavo.feature.checks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.checks.CausePlaceLabel
import dev.clomie.octavo.core.checks.CauseState
import dev.clomie.octavo.core.checks.CauseView
import dev.clomie.octavo.core.checks.Check
import dev.clomie.octavo.core.checks.CheckSource
import dev.clomie.octavo.core.checks.FailureButton
import dev.clomie.octavo.core.checks.FailureButtonSize
import dev.clomie.octavo.core.checks.HandMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.time.toClockText

/** 失敗したチェック。原因の行と、原因のファイル・ログ・再実行・コピーする印を持つ */
@Composable
internal fun FailedItem(
    check: Check,
    cause: CauseState?,
    isSelected: Boolean,
    canRerun: Boolean,
    onPerform: (ChecksAction) -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onOpenLog: (Check) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    // 画面に出たチェックだけ、原因を読む
    val currentPerform by rememberUpdatedState(onPerform)
    LaunchedEffect(check.id) { currentPerform(ChecksAction.Show(check)) }
    Column(
        modifier
            .fillMaxWidth()
            .requiredRule(check.isRequired, colors.removed)
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            GlyphIcon(Glyph.Close, "Failure", size = 14.dp, tint = colors.removed, strokeWidth = 3f)
            Text(
                check.name,
                style = OctavoTheme.type.item.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.weight(1f),
            )
            Text(check.duration?.toClockText().orEmpty(), style = OctavoTheme.type.meta, color = colors.subtle)
        }
        CauseView(cause, onRetry = { onPerform(ChecksAction.Retry(check)) }, Modifier.padding(top = 5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val place = (cause as? CauseState.Found)?.cause?.place
            CausePlaceLabel(place, place?.position?.let { { onOpenDiff(it) } }, Modifier.weight(1f))
            Buttons(check, isSelected, canRerun, onPerform, onOpenLog)
        }
    }
}

/** ログ全文・再実行・コピーする印 */
@Composable
private fun Buttons(
    check: Check,
    isSelected: Boolean,
    canRerun: Boolean,
    onPerform: (ChecksAction) -> Unit,
    onOpenLog: (Check) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FailureButton(Glyph.Log, "View full log", enabled = check.hasPage, onClick = { onOpenLog(check) })
        // 再実行できるのは、Actions のジョブだけである。ほかのチェックは、場所だけを空ける
        if (check.source is CheckSource.ActionsJob) {
            FailureButton(
                Glyph.Reload,
                "Re-run job",
                enabled = canRerun,
                onClick = { onPerform(ChecksAction.Rerun(check)) },
            )
        } else {
            Box(Modifier.size(FailureButtonSize))
        }
        HandMark(isSelected, onToggle = { onPerform(ChecksAction.Select(check.id)) })
    }
}

/** マージに必須のチェックの行の左端に、状態の色の線を引く。必須でなければ何もしない */
internal fun Modifier.requiredRule(
    isRequired: Boolean,
    color: Color,
): Modifier =
    if (!isRequired) {
        this
    } else {
        drawBehind { drawRect(color, size = Size(3.dp.toPx(), size.height)) }
    }
