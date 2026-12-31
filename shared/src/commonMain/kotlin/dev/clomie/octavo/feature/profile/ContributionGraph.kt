package dev.clomie.octavo.feature.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.core.design.OctavoColors
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.text.countText
import dev.clomie.octavo.core.time.DatePattern
import dev.clomie.octavo.core.time.LocalDatePattern
import dev.clomie.octavo.core.time.toDateText
import kotlinx.datetime.LocalDate
import kotlinx.datetime.format.MonthNames

/** 1 年分の活動の多さを、週ごとの列に並べて色で示す。初めは、最近の週を見せる */
@Composable
internal fun ContributionGraph(
    calendar: ContributionCalendar,
    selected: ContributionDay?,
    onSelect: (ContributionDay) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    val measurer = rememberTextMeasurer()
    val labelStyle = OctavoTheme.type.meta.copy(fontSize = 10.sp, lineHeight = 12.sp, color = colors.subtle)
    val currentOnSelect by rememberUpdatedState(onSelect)
    Column(modifier.padding(top = 10.dp, bottom = 6.dp)) {
        Canvas(
            Modifier
                .fillMaxWidth()
                // 幅に収まらない分は、右の端まで送った所から見せる
                .horizontalScroll(rememberScrollState(initial = Int.MAX_VALUE))
                .padding(horizontal = ScreenEdge)
                .size(width = Step * calendar.weeks.size, height = LabelHeight + Step * DAYS)
                .semantics { contentDescription = "Contributions: ${calendar.total}" }
                .pointerInput(calendar) {
                    detectTapGestures { tap -> calendar.dayAt(tap, this)?.let { currentOnSelect(it) } }
                },
        ) {
            drawMonths(calendar, measurer, labelStyle)
            drawDays(calendar, selected, colors)
        }
        Caption(selected)
    }
}

/** 選んだ日の数と、色の意味 */
@Composable
private fun Caption(selected: ContributionDay?) {
    val colors = OctavoTheme.colors
    val meta = OctavoTheme.type.meta
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenEdge).heightIn(min = 26.dp),
    ) {
        Text(selected?.label(LocalDatePattern.current).orEmpty(), Modifier.weight(1f), style = meta)
        Text("Less", style = meta, color = colors.subtle)
        for (level in 0..ContributionDay.MAX_LEVEL) {
            Box(Modifier.size(CellSize).background(colors.contribution(level), RoundedCornerShape(CellCorner)))
        }
        Text("More", style = meta, color = colors.subtle)
    }
}

private fun ContributionDay.label(pattern: DatePattern): String =
    "${countText(count, "contribution")} on ${LocalDate.parse(date).toDateText(pattern)}"

/** 月が替わった週の上に、月の名前を書く。左の端の月は、すぐ右の月と重なるときに省く */
private fun DrawScope.drawMonths(
    calendar: ContributionCalendar,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val months = calendar.weeks.map { it.first().month }
    months.forEachIndexed { week, month ->
        if (week > 0 && months[week - 1] == month) return@forEachIndexed
        if (week == 0 && months.getOrNull(1) != month) return@forEachIndexed
        drawText(
            measurer,
            MonthNames.ENGLISH_ABBREVIATED.names[month.substringAfter('-').toInt() - 1],
            topLeft = Offset(week * Step.toPx(), 0f),
            style = style,
            softWrap = false,
        )
    }
}

private fun DrawScope.drawDays(
    calendar: ContributionCalendar,
    selected: ContributionDay?,
    colors: OctavoColors,
) {
    val cell = Size(CellSize.toPx(), CellSize.toPx())
    val corner = CornerRadius(CellCorner.toPx())
    calendar.weeks.forEachIndexed { week, days ->
        for (day in days) {
            val place = Offset(week * Step.toPx(), LabelHeight.toPx() + day.weekday * Step.toPx())
            drawRoundRect(colors.contribution(day.level), place, cell, corner)
            if (day == selected) drawRoundRect(colors.text, place, cell, corner, Stroke(1.5.dp.toPx()))
        }
    }
}

/** [tap] に近い日。月の名前や、まだ来ていない日なら null */
private fun ContributionCalendar.dayAt(
    tap: Offset,
    density: Density,
): ContributionDay? =
    with(density) {
        val week = (tap.x / Step.toPx()).toInt()
        val weekday = ((tap.y - LabelHeight.toPx()) / Step.toPx()).toInt()
        weeks.getOrNull(week)?.firstOrNull { it.weekday == weekday }
    }

/** 活動の多さ [level] を示す色 */
private fun OctavoColors.contribution(level: Int): Color =
    if (level == 0) raised else lerp(surface, added, Shades[level - 1])

private val Shades = listOf(0.3f, 0.52f, 0.76f, 1f)
private val CellSize = 11.dp
private val CellCorner = 2.5.dp
private val Step = 14.dp
private val LabelHeight = 16.dp
private const val DAYS = 7
