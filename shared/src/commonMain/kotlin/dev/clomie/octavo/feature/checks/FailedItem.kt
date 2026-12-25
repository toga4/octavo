package dev.clomie.octavo.feature.checks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.checks.Cause
import dev.clomie.octavo.core.checks.CausePlace
import dev.clomie.octavo.core.checks.Check
import dev.clomie.octavo.core.checks.CheckSource
import dev.clomie.octavo.core.checks.isFailureLine
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.DiffPosition

/** 失敗したチェック。原因の行と、原因のファイル・ログ・再実行・Claude に渡す印を持つ */
@Composable
internal fun FailedItem(
    check: Check,
    cause: CauseState?,
    isSelected: Boolean,
    canRerun: Boolean,
    onPerform: (ChecksAction) -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onOpenInBrowser: (String) -> Unit,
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
            GlyphIcon(Glyph.Close, "失敗", size = 14.dp, tint = colors.removed, strokeWidth = 3f)
            Text(
                check.name,
                style = OctavoTheme.type.item.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.weight(1f),
            )
            Text(check.duration?.toClockText().orEmpty(), style = OctavoTheme.type.meta, color = colors.subtle)
        }
        when (cause) {
            CauseState.Loading -> Skeleton()
            is CauseState.Found -> Excerpt(cause.cause)
            CauseState.Retry -> RetryBox { onPerform(ChecksAction.Retry(check)) }
            CauseState.Missing, null -> Unit
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val place = (cause as? CauseState.Found)?.cause?.place
            if (place == null) {
                Box(Modifier.height(34.dp).weight(1f))
            } else {
                PlaceLabel(place, onOpenDiff, Modifier.weight(1f))
            }
            Buttons(check, isSelected, canRerun, onPerform, onOpenInBrowser)
        }
    }
}

/** ログ全文・再実行・Claude に渡す印 */
@Composable
private fun Buttons(
    check: Check,
    isSelected: Boolean,
    canRerun: Boolean,
    onPerform: (ChecksAction) -> Unit,
    onOpenInBrowser: (String) -> Unit,
) {
    val colors = OctavoTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        ActionButton(
            Glyph.Log,
            "ログ全文",
            enabled = check.url != null,
            onClick = { check.url?.let(onOpenInBrowser) },
        )
        // 再実行できるのは、Actions のジョブだけである。ほかのチェックは、場所だけを空ける
        if (check.source is CheckSource.ActionsJob) {
            ActionButton(
                Glyph.Reload,
                "再実行",
                enabled = canRerun,
                onClick = { onPerform(ChecksAction.Rerun(check)) },
            )
        } else {
            Box(Modifier.size(width = 38.dp, height = 34.dp))
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(width = 38.dp, height = 34.dp)
                    .toggleable(
                        isSelected,
                        role = Role.Checkbox,
                        onValueChange = { onPerform(ChecksAction.Select(check.id)) },
                    ).semantics { contentDescription = "Claude に渡す" },
        ) {
            // 黄色は、利用者が付けた印だけに使う
            CheckMark(isSelected, color = if (isSelected) colors.mark else colors.subtle, tickColor = colors.onMark)
        }
    }
}

@Composable
private fun PlaceLabel(
    place: CausePlace,
    onOpenDiff: (DiffPosition) -> Unit,
    modifier: Modifier = Modifier,
) {
    val position = place.position
    val link =
        position?.let { Modifier.clickable(onClickLabel = "差分を開く", role = Role.Button) { onOpenDiff(it) } } ?: Modifier
    Box(modifier.then(link).heightIn(min = 34.dp), contentAlignment = Alignment.CenterStart) {
        Text(
            place.label,
            style = OctavoTheme.type.label,
            color = if (position == null) OctavoTheme.colors.subtle else OctavoTheme.colors.text,
        )
    }
}

@Composable
private fun ActionButton(
    glyph: Glyph,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = OctavoTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(width = 38.dp, height = 34.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        GlyphIcon(glyph, description, tint = if (enabled) colors.subtle else colors.line)
    }
}

/** 原因の行。失敗を示す行は赤で、残りは本文の色で見せる */
@Composable
private fun Excerpt(cause: Cause) {
    val colors = OctavoTheme.colors
    val code = OctavoTheme.type.code(11.sp).copy(textIndent = TextIndent(restLine = 12.sp))
    ExcerptBox {
        cause.lines.forEach { line ->
            Text(
                line,
                style = code,
                color = if (isFailureLine(line)) colors.removed else colors.text,
                maxLines = MAX_LINE_ROWS,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (cause.more > 0) Text("他 ${cause.more}", style = code, color = colors.subtle)
    }
}

@Composable
private fun Skeleton() {
    val colors = OctavoTheme.colors
    ExcerptBox {
        listOf(0.9f, 0.55f).forEach { width ->
            Box(Modifier.fillMaxWidth(width).height(10.dp).background(colors.raised, RoundedCornerShape(3.dp)))
        }
    }
}

@Composable
private fun RetryBox(onClick: () -> Unit) {
    ExcerptBox(Modifier.clickable(onClickLabel = "もう一度", role = Role.Button, onClick = onClick)) {
        GlyphIcon(Glyph.Reload, "原因を読み直す", tint = OctavoTheme.colors.subtle)
    }
}

@Composable
private fun ExcerptBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier =
            modifier
                .padding(top = 5.dp)
                .fillMaxWidth()
                .background(OctavoTheme.colors.surface, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        content()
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

/** 原因の 1 行を、画面に折り返して見せる行数の上限 */
private const val MAX_LINE_ROWS = 3
