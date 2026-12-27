package dev.clomie.octavo.core.time

import dev.clomie.octavo.core.text.countText
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** 経った時間を、いちばん大きい単位だけで、短く表す。一覧のように、時刻が縦に並ぶ所で使う */
fun Duration.toShortText(): String = toAge()?.let { "${it.count}${it.unit.short}" } ?: NOW

/** 経った時間を、文の中で読める言い方にする */
fun Duration.toAgoText(): String = toAge()?.let { "${countText(it.count, it.unit.noun)} ago" } ?: NOW

/** 残りの時間 */
fun Duration.toLeftText(): String = "${if (this < 1.minutes) "<1m" else toShortText()} left"

private class Age(
    val count: Int,
    val unit: AgeUnit,
)

private enum class AgeUnit(
    val short: String,
    val noun: String,
) {
    Minute("m", "minute"),
    Hour("h", "hour"),
    Day("d", "day"),
    Week("w", "week"),
    Month("mo", "month"),
    Year("y", "year"),
}

/** 1 分に満たなければ null */
private fun Duration.toAge(): Age? {
    val days = inWholeDays.toInt()
    return when {
        this < 1.minutes -> null
        this < 1.hours -> Age(inWholeMinutes.toInt(), AgeUnit.Minute)
        this < 1.days -> Age(inWholeHours.toInt(), AgeUnit.Hour)
        days < 7 -> Age(days, AgeUnit.Day)
        days < 30 -> Age(days / 7, AgeUnit.Week)
        days < 365 -> Age(days / 30, AgeUnit.Month)
        else -> Age(days / 365, AgeUnit.Year)
    }
}

private const val NOW = "now"
