package dev.clomie.octavo.core.time

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class RelativeTimeTest {
    @Test
    fun usesLargestUnit() {
        assertEquals(
            listOf("now", "now", "59m", "23h", "6d", "1w", "4w", "1mo", "11mo", "1y"),
            // 端末の時計が GitHub より遅れていると、負の値になる
            listOf((-5).seconds, 59.seconds, 59.minutes, 23.hours, 6.days, 7.days, 29.days, 30.days, 359.days, 365.days)
                .map { it.toShortText() },
        )
    }

    @Test
    fun pointsToPastTime() {
        assertEquals("now", 59.seconds.toAgoText())
        assertEquals("1 minute ago", 60.seconds.toAgoText())
        assertEquals("3 hours ago", 3.hours.toAgoText())
    }

    @Test
    fun tellsTimeLeft() {
        assertEquals("<1m left", 59.seconds.toLeftText())
        assertEquals("2d left", 2.days.toLeftText())
    }
}
