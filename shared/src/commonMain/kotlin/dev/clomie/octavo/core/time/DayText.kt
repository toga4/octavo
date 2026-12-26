package dev.clomie.octavo.core.time

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.number

/** [today] に見せる日付。今年なら年を省く */
fun LocalDate.toDayText(today: LocalDate): String {
    val text = "${month.number}/$day (${DAYS[dayOfWeek.ordinal]})"
    return when {
        this == today -> "今日"
        this == today.minus(1, DateTimeUnit.DAY) -> "昨日"
        year == today.year -> text
        else -> "$year/$text"
    }
}

/** 時と分 */
fun LocalTime.toMinuteText(): String = "$hour:${"$minute".padStart(2, '0')}"

/** 月曜から始まる曜日 */
private const val DAYS = "月火水木金土日"
