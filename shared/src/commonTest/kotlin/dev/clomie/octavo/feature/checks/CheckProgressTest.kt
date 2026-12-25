package dev.clomie.octavo.feature.checks

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class CheckProgressTest {
    @Test
    fun estimatesProgressFromPreviousDuration() {
        assertEquals(0.5f, progressOf(60.seconds, 120.seconds))
        assertEquals(0f, progressOf(Duration.ZERO, 120.seconds))
        // 前回より長くかかっても、終わった印にはしない
        assertEquals(0.95f, progressOf(300.seconds, 120.seconds))
        assertEquals(0f, progressOf(10.seconds, Duration.ZERO))
    }
}
