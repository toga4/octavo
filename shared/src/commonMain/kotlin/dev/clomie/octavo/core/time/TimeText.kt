package dev.clomie.octavo.core.time

import dev.clomie.octavo.core.text.countText
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** 一覧のように、時刻が縦に並ぶ所に書く、短い時刻 */
fun Instant.toShortText(
    now: Instant,
    pattern: DatePattern,
    zone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): String {
    val passed = now - this
    return if (passed < CountedTime) passed.toShortText() else toDateText(now, pattern, zone)
}

/** 人の名前の隣のように、文の中で読む時刻 */
fun Instant.toAgoText(
    now: Instant,
    pattern: DatePattern,
    zone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): String {
    val passed = now - this
    return if (passed < CountedTime) passed.toAgoText() else "on ${toDateText(now, pattern, zone)}"
}

/** これから来る時刻までの、残りの時間 */
fun Instant.toLeftText(
    now: Instant,
    pattern: DatePattern,
    zone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): String {
    val left = this - now
    return when {
        left < 1.minutes -> "<1m left"
        left < CountedTime -> "${left.toShortText()} left"
        else -> "Until ${toDateText(now, pattern, zone)}"
    }
}

/** 曜日から分までの日時 */
fun Instant.toFullText(
    datePattern: DatePattern,
    timePattern: TimePattern,
    zone: TimeZone = TimeZoneContext.System.currentTimeZone(),
): String {
    val local = toLocalDateTime(zone)
    return "${local.date.toFullDateText(datePattern)}, ${timePattern.write(local.time)}"
}

private fun Instant.toDateText(
    now: Instant,
    pattern: DatePattern,
    zone: TimeZone,
): String = toLocalDateTime(zone).date.toShortDateText(now.toLocalDateTime(zone).date, pattern)

/**
 * 今との差で書く時間の長さ。これより離れた時刻は、日付で書く。
 *
 * 週や月で数えると、どの日のことかが分からない。
 * GitHub の Web は 30 日まで差で書くが、週で数えないように、短くしている。
 */
private val CountedTime = 7.days

/** 差だけからは日付を書けないため、ほかのファイルには、時刻から書く関数だけを見せる */
private fun Duration.toShortText(): String = toAge()?.let { "${it.count}${it.unit.short}" } ?: NOW

private fun Duration.toAgoText(): String = toAge()?.let { "${countText(it.count, it.unit.noun)} ago" } ?: NOW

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
}

/** いちばん大きい単位で数える。1 分に満たなければ null */
private fun Duration.toAge(): Age? =
    when {
        this < 1.minutes -> null
        this < 1.hours -> Age(inWholeMinutes.toInt(), AgeUnit.Minute)
        this < 1.days -> Age(inWholeHours.toInt(), AgeUnit.Hour)
        else -> Age(inWholeDays.toInt(), AgeUnit.Day)
    }

private const val NOW = "now"
