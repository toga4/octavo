package dev.clomie.octavo.core.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.format.DayOfWeekNames
import kotlinx.datetime.format.MonthNames
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number

/** [DatePattern] で、日付のどこを書くかを表す記号 */
enum class DateSymbol(
    val letters: String,
    internal val unit: Unit,
    private val read: (LocalDate) -> String,
) {
    Year("yyyy", Unit.Year, { it.year.padded(4) }),
    ShortYear("yy", Unit.Year, { (it.year % 100).padded(2) }),
    MonthName("MMM", Unit.Month, { MonthNames.ENGLISH_ABBREVIATED.names[it.month.number - 1] }),
    PaddedMonth("MM", Unit.Month, { it.month.number.padded(2) }),
    Month("M", Unit.Month, { "${it.month.number}" }),
    PaddedDay("dd", Unit.Day, { it.day.padded(2) }),
    Day("d", Unit.Day, { "${it.day}" }),
    DayName("EEE", Unit.DayOfWeek, { DayOfWeekNames.ENGLISH_ABBREVIATED.names[it.dayOfWeek.isoDayNumber - 1] }),
    ;

    fun write(date: LocalDate): String = read(date)

    internal enum class Unit { Year, Month, Day, DayOfWeek }
}

internal fun Int.padded(length: Int): String = toString().padStart(length, '0')
