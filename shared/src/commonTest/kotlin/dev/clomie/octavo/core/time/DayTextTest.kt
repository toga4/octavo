package dev.clomie.octavo.core.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class DayTextTest {
    @Test
    fun omitsWhatIsKnown() {
        val today = LocalDate(2026, 1, 2)

        assertEquals("今日", today.toDayText(today))
        assertEquals("昨日", LocalDate(2026, 1, 1).toDayText(today))
        assertEquals("2025/12/31 (水)", LocalDate(2025, 12, 31).toDayText(today))
        assertEquals("12/6 (日)", LocalDate(2026, 12, 6).toDayText(today))
    }

    @Test
    fun padsMinutes() =
        assertEquals(listOf("9:05", "23:40"), listOf(LocalTime(9, 5), LocalTime(23, 40)).map { it.toMinuteText() })
}
