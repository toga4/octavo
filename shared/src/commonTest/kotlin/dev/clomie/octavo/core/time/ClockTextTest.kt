package dev.clomie.octavo.core.time

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ClockTextTest {
    @Test
    fun formatsDuration() {
        assertEquals("0:00", Duration.ZERO.toClockText())
        assertEquals("0:55", 55.seconds.toClockText())
        assertEquals("1:12", 72.seconds.toClockText())
        assertEquals("12:03", (12.minutes + 3.seconds).toClockText())
        assertEquals("1:02:03", (1.hours + 2.minutes + 3.seconds).toClockText())
        assertEquals("0:00", (-5).seconds.toClockText())
    }
}
