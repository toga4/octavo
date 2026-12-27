package dev.clomie.octavo.core.time

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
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
        else -> "${toDateText()}, $year"
    }

/** 曜日と月日 */
fun LocalDate.toDateText(): String = format(DateFormat)

/** 時と分 */
fun LocalTime.toMinuteText(): String = "$hour:${"$minute".padStart(2, '0')}"

private val DateFormat =
    LocalDate.Format {
        dayOfWeek(DayOfWeekNames.ENGLISH_ABBREVIATED)
        chars(", ")
        monthName(MonthNames.ENGLISH_ABBREVIATED)
        char(' ')
        day(padding = Padding.NONE)
    }
