package dev.clomie.octavo.feature.checks

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class CheckTimeTest {
    @Test
    fun formatsDuration() {
        assertEquals("0:00", Duration.ZERO.toClockText())
        assertEquals("0:55", 55.seconds.toClockText())
        assertEquals("1:12", 72.seconds.toClockText())
        assertEquals("12:03", (12.minutes + 3.seconds).toClockText())
        assertEquals("1:02:03", (1.hours + 2.minutes + 3.seconds).toClockText())
        assertEquals("0:00", (-5).seconds.toClockText())
    }

    @Test
    fun estimatesProgressFromPreviousDuration() {
        assertEquals(0.5f, progressOf(60.seconds, 120.seconds))
        assertEquals(0f, progressOf(Duration.ZERO, 120.seconds))
        // 前回より長くかかっても、終わった印にはしない
        assertEquals(0.95f, progressOf(300.seconds, 120.seconds))
        assertEquals(0f, progressOf(10.seconds, Duration.ZERO))
    }
}
