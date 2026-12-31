package dev.clomie.octavo.core.time

import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class TimeTextTest {
    private val now = Instant.parse("2026-01-20T12:00:00Z")
    private val tokyo = UtcOffset(hours = 9).asTimeZone()

    @Test
    fun countsRecentTime() =
        assertEquals(
            listOf("now", "now", "59m", "23h", "6d"),
            // 端末の時計が GitHub より遅れていると、これから来る時刻になる
            listOf((-5).seconds, 59.seconds, 59.minutes, 23.hours, 7.days - 1.seconds)
                .map { (now - it).toShortText(now, DatePattern.Default, TimeZone.UTC) },
        )

    @Test
    fun datesOldTime() =
        assertEquals(
            listOf("Jan 13", "Jan 1", "Dec 31, 2025", "Jan 20, 2025"),
            listOf(7.days, 19.days, 20.days, 365.days).map {
                (now - it).toShortText(now, DatePattern.Default, TimeZone.UTC)
            },
        )

    @Test
    fun readsInSentence() =
        assertEquals(
            listOf("now", "1 minute ago", "3 hours ago", "6 days ago", "on Jan 13", "on Dec 31, 2025"),
            listOf(59.seconds, 60.seconds, 3.hours, 6.days, 7.days, 20.days)
                .map { (now - it).toAgoText(now, DatePattern.Default, TimeZone.UTC) },
        )

    @Test
    fun tellsTimeLeft() =
        assertEquals(
            listOf("<1m left", "2d left", "Until Jan 27", "Until Jan 20, 2027"),
            listOf(59.seconds, 2.days, 7.days, 365.days).map {
                (now + it).toLeftText(now, DatePattern.Default, TimeZone.UTC)
            },
        )

    /** 日付と年は、端末の時刻帯で決まる */
    @Test
    fun followsTimeZone() {
        val time = Instant.parse("2025-12-31T15:05:00Z")

        assertEquals(
            listOf("Dec 31, 2025", "Jan 1"),
            listOf(TimeZone.UTC, tokyo).map { time.toShortText(now, DatePattern.Default, it) },
        )
        assertEquals("Thu, Jan 1, 2026, 0:05", time.toFullText(DatePattern.Default, TimePattern.Default, tokyo))
    }

    @Test
    fun writesInChosenPattern() {
        val pattern = DatePattern("yyyy-MM-dd")
        val time = now - 7.days

        assertEquals(
            listOf("6d", "2026-01-13", "on 2026-01-13", "Until 2026-01-27", "Tue, 2026-01-13, 12:00 PM"),
            listOf(
                (now - 6.days).toShortText(now, pattern, TimeZone.UTC),
                time.toShortText(now, pattern, TimeZone.UTC),
                time.toAgoText(now, pattern, TimeZone.UTC),
                (now + 7.days).toLeftText(now, pattern, TimeZone.UTC),
                time.toFullText(pattern, TimePattern("h:mm a"), TimeZone.UTC),
            ),
        )
    }
}
