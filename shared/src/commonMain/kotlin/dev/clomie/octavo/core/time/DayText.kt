package dev.clomie.octavo.core.time

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.LocalTime
import kotlinx.datetime.format
import kotlinx.datetime.format.DayOfWeekNames
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.format.Padding
import kotlinx.datetime.format.char
import kotlinx.datetime.minus

/** [today] に見せる日付。今年なら年を省く */
fun LocalDate.toDayText(today: LocalDate): String =
    when {
        this == today -> "Today"
        this == today.minus(1, DateTimeUnit.DAY) -> "Yesterday"
        year == today.year -> toDateText()
        else -> toFullDateText()
    }

/** 曜日と月日 */
fun LocalDate.toDateText(): String = format(DateFormat)

/** 曜日と年月日。期限のように、人が決めた日付と、詳しい日時に使う */
fun LocalDate.toFullDateText(): String = "${toDateText()}, $year"

/** 時と分 */
fun LocalTime.toMinuteText(): String = format(MinuteFormat)

private val MinuteFormat =
    LocalTime.Format {
        hour(Padding.NONE)
        char(':')
        minute()
    }

private val DateFormat =
    LocalDate.Format {
        dayOfWeek(DayOfWeekNames.ENGLISH_ABBREVIATED)
        chars(", ")
        monthName(MonthNames.ENGLISH_ABBREVIATED)
        char(' ')
        day(padding = Padding.NONE)
    }

/** 曜日を省いた日付。[base] と違う年なら、年を付ける */
internal fun LocalDate.toShortDateText(base: LocalDate): String {
    val text = format(ShortDateFormat)
    return if (year == base.year) text else "$text, $year"
}

/** 期間の始まりと終わり。いつの年のことかが分かるように、いつも年を付ける */
fun LocalDateRange.toPeriodText(): String =
    "${start.toShortDateText(endInclusive)} – ${endInclusive.format(ShortDateFormat)}, ${endInclusive.year}"

private val ShortDateFormat =
    LocalDate.Format {
        monthName(MonthNames.ENGLISH_ABBREVIATED)
        char(' ')
        day(Padding.NONE)
    }
