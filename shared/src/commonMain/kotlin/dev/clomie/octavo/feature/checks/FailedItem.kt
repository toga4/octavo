package dev.clomie.octavo.feature.checks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import dev.clomie.octavo.core.checks.CauseState
import dev.clomie.octavo.core.checks.Check
import dev.clomie.octavo.core.checks.CheckSource
import dev.clomie.octavo.core.checks.FailureDetail
import dev.clomie.octavo.core.checks.look
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.time.toClockText

/** 失敗したか、取り消したチェック。名前の行を押すと、ログを開く */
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
    val look = check.result.look(colors)
    // 画面に出たチェックだけ、原因を読む
    val currentPerform by rememberUpdatedState(onPerform)
    LaunchedEffect(check.id) { currentPerform(ChecksAction.Show(check)) }
    Column(modifier.fillMaxWidth().requiredRule(check.isRequired, look.color)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .opensLog(check, onOpenLog)
                    .heightIn(min = 34.dp)
                    .padding(horizontal = ScreenEdge),
        ) {
            GlyphIcon(look.glyph, look.label, size = 14.dp, tint = look.color, strokeWidth = 3f)
            Text(
                check.name,
                style = OctavoTheme.type.item.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.weight(1f),
            )
            Text(check.duration?.toClockText().orEmpty(), style = OctavoTheme.type.meta, color = colors.subtle)
            LogMark(check)
        }
        val position = (cause as? CauseState.Found)?.cause?.place?.position
        FailureDetail(
            cause,
            onRetry = { onPerform(ChecksAction.Retry(check)) },
            onOpenPlace = position?.let { { onOpenDiff(it) } },
            onRerun = { onPerform(ChecksAction.Rerun(check)) }.takeIf { check.source is CheckSource.ActionsJob },
            canRerun = canRerun,
            isSelected = isSelected,
            onSelect = { onPerform(ChecksAction.Select(check.id)) },
        )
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
