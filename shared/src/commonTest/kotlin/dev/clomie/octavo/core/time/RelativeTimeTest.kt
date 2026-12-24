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
            listOf("今", "今", "59 分", "23 時間", "6 日", "1 週間", "4 週間", "1 か月", "11 か月", "1 年"),
            // 端末の時計が GitHub より遅れていると、負の値になる
            listOf((-5).seconds, 59.seconds, 59.minutes, 23.hours, 6.days, 7.days, 29.days, 30.days, 359.days, 365.days)
                .map { it.toShortText() },
        )
    }

    @Test
    fun pointsToPastTime() {
        assertEquals("今", 59.seconds.toAgoText())
        assertEquals("1 分前", 60.seconds.toAgoText())
    }
}
