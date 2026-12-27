package dev.clomie.octavo.core.checks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.CheckMark
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text

/** 失敗したジョブやチェックの行の下に続ける、原因・その場所・再実行・コピーする印 */
@Composable
fun FailureDetail(
    cause: CauseState?,
    onRetry: () -> Unit,
    /** 原因の場所を押せなければ null */
    onOpenPlace: (() -> Unit)?,
    /** 再実行できるのは、Actions のジョブだけである。ほかのチェックなら null */
    onRerun: (() -> Unit)?,
    canRerun: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.padding(start = ScreenEdge, end = ScreenEdge, bottom = 2.dp)) {
    CauseView(cause, onRetry)
    // 印の右端を、上の行の右端にそろえる
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.offset(x = 10.dp)) {
        val place = (cause as? CauseState.Found)?.cause?.place
        CausePlaceLabel(place, onOpenPlace, Modifier.weight(1f).offset(x = (-10).dp))
        if (onRerun != null) FailureButton(Glyph.Reload, "Re-run job", canRerun, onRerun)
        HandMark(isSelected, onSelect)
    }
}

/** 失敗したチェックの原因。見つからなければ、何も描かない */
@Composable
private fun CauseView(
    cause: CauseState?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (cause) {
        CauseState.Loading -> Skeleton(modifier)
        is CauseState.Found -> Excerpt(cause.cause, modifier)
        CauseState.Retry -> RetryBox(onRetry, modifier)
        CauseState.Missing, null -> Unit
    }
}

/** 原因のファイルと行。[onOpen] が null なら、押せない。[place] が分からなければ、場所だけを空ける */
@Composable
private fun CausePlaceLabel(
    place: CausePlace?,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val link =
        onOpen?.let { Modifier.clickable(onClickLabel = "View code", role = Role.Button, onClick = it) } ?: Modifier
    Box(
        modifier.then(if (place == null) Modifier else link).heightIn(min = FailureButtonSize.height),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (place != null) {
            Text(
                place.label,
                style = OctavoTheme.type.label,
                color = if (onOpen == null) OctavoTheme.colors.subtle else OctavoTheme.colors.text,
            )
        }
    }
}

/** 失敗したチェックの右下に並べるボタン */
@Composable
private fun FailureButton(
    glyph: Glyph,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier.size(FailureButtonSize).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        GlyphIcon(glyph, description, tint = if (enabled) colors.subtle else colors.line)
    }
}

/** 失敗をコピーに含めるかを選ぶ印 */
@Composable
private fun HandMark(
    isSelected: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(FailureButtonSize)
                .toggleable(isSelected, role = Role.Checkbox, onValueChange = { onToggle() })
                .semantics { contentDescription = "Include in copy" },
    ) {
        // 黄色は、利用者が付けた印だけに使う
        CheckMark(isSelected, color = if (isSelected) colors.mark else colors.subtle, tickColor = colors.onMark)
    }
}

private val FailureButtonSize = DpSize(width = 38.dp, height = 34.dp)

/** 原因の行。失敗を示す行は赤で、残りは本文の色で見せる */
@Composable
private fun Excerpt(
    cause: Cause,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val code = OctavoTheme.type.code(11.sp).copy(textIndent = TextIndent(restLine = 12.sp))
    ExcerptBox(modifier) {
        cause.lines.forEach { line ->
            Text(
                line,
                style = code,
                color = if (isFailureLine(line)) colors.removed else colors.text,
                maxLines = MAX_LINE_ROWS,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (cause.more > 0) Text("+${cause.more}", style = code, color = colors.subtle)
    }
}

@Composable
private fun Skeleton(modifier: Modifier = Modifier) {
    val colors = OctavoTheme.colors
    ExcerptBox(modifier) {
        listOf(0.9f, 0.55f).forEach { width ->
            Box(Modifier.fillMaxWidth(width).height(10.dp).background(colors.raised, RoundedCornerShape(3.dp)))
        }
    }
}

@Composable
private fun RetryBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ExcerptBox(modifier.clickable(onClickLabel = "Retry", role = Role.Button, onClick = onClick)) {
        GlyphIcon(Glyph.Reload, "Reload the cause", tint = OctavoTheme.colors.subtle)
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
                .fillMaxWidth()
                .background(OctavoTheme.colors.surface, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        content()
    }
}

/** 原因の 1 行を、画面に折り返して見せる行数の上限 */
private const val MAX_LINE_ROWS = 3
