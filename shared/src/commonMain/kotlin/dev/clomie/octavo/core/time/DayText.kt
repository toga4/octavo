package dev.clomie.octavo.core.time

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.LocalTime
import kotlinx.datetime.format
import kotlinx.datetime.format.Padding
import kotlinx.datetime.format.char
import kotlinx.datetime.minus

/** [today] に見せる日付。今年なら年を省く */
fun LocalDate.toDayText(
    today: LocalDate,
    pattern: DatePattern,
): String =
    when (this) {
        today -> "Today"
        today.minus(1, DateTimeUnit.DAY) -> "Yesterday"
        else -> pattern.writeWithDayName(this, isShort = year == today.year)
    }

/** 曜日と月日 */
fun LocalDate.toDateText(pattern: DatePattern): String = pattern.writeWithDayName(this, isShort = true)

/** 曜日と年月日。期限のように、人が決めた日付と、詳しい日時に使う */
fun LocalDate.toFullDateText(pattern: DatePattern): String = pattern.writeWithDayName(this, isShort = false)

/** 曜日を省いた日付。[base] と違う年なら、年を付ける */
internal fun LocalDate.toShortDateText(
    base: LocalDate,
    pattern: DatePattern,
): String = pattern.write(this, isShort = year == base.year)

/** 期間の始まりと終わり。いつの年のことかが分かるように、いつも年を付ける。同じ年なら、端にある方だけに付ける */
fun LocalDateRange.toPeriodText(pattern: DatePattern): String {
    val isSameYear = start.year == endInclusive.year
    val from = pattern.write(start, isShort = isSameYear && !pattern.startsWithYear)
    val to = pattern.write(endInclusive, isShort = isSameYear && pattern.startsWithYear)
    return "$from – $to"
}

/** 時と分 */
fun LocalTime.toMinuteText(): String = format(MinuteFormat)

private val MinuteFormat =
    LocalTime.Format {
        hour(Padding.NONE)
        char(':')
        minute()
    }
