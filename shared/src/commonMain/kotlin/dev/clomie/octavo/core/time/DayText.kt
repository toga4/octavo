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
        else -> toFullDateText()
    }

/** 曜日と月日 */
fun LocalDate.toDateText(): String = format(DateFormat)

/** 曜日と年月日。期限のように、別の年と取り違えられる日付に使う */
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

/** 曜日を省いた日付。期間の始まりと終わりのように、続けて並べるときに使う */
fun LocalDate.toShortDateText(): String = format(ShortDateFormat)

private val ShortDateFormat =
    LocalDate.Format {
        monthName(MonthNames.ENGLISH_ABBREVIATED)
        char(' ')
        day(Padding.NONE)
    }
