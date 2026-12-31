package dev.clomie.octavo.core.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class DayTextTest {
    @Test
    fun omitsWhatIsKnown() {
        val today = LocalDate(2026, 1, 2)

        assertEquals("Today", today.toDayText(today))
        assertEquals("Yesterday", LocalDate(2026, 1, 1).toDayText(today))
        assertEquals("Wed, Dec 31, 2025", LocalDate(2025, 12, 31).toDayText(today))
        assertEquals("Sun, Dec 6", LocalDate(2026, 12, 6).toDayText(today))
    }

    @Test
    fun tellsYearOfPeriod() {
        assertEquals("Jan 5 – Jan 18, 2026", (LocalDate(2026, 1, 5)..LocalDate(2026, 1, 18)).toPeriodText())
        assertEquals("Dec 28, 2026 – Jan 10, 2027", (LocalDate(2026, 12, 28)..LocalDate(2027, 1, 10)).toPeriodText())
    }

    @Test
    fun padsMinutes() =
        assertEquals(listOf("9:05", "23:40"), listOf(LocalTime(9, 5), LocalTime(23, 40)).map { it.toMinuteText() })
}
