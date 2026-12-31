package dev.clomie.octavo.core.time

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateRange
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals

class DayTextTest {
    private val today = LocalDate(2026, 1, 2)
    private val lastYear = LocalDate(2025, 12, 31)
    private val thisYear = LocalDate(2026, 12, 6)

    @Test
    fun omitsWhatIsKnown() =
        assertEquals(
            listOf("Today", "Yesterday", "Wed, Dec 31, 2025", "Sun, Dec 6"),
            listOf(today, LocalDate(2026, 1, 1), lastYear, thisYear).map { it.toDayText(today, DatePattern.Default) },
        )

    /** 曜日を書く書式では、曜日を重ねない */
    @Test
    fun writesDayNameOnce() {
        val pattern = DatePattern("[yyyy年]M月d日(EEE)")

        assertEquals(
            listOf("2025年12月31日(Wed)", "12月6日(Sun)"),
            listOf(lastYear, thisYear).map { it.toDayText(today, pattern) },
        )
        assertEquals("2026年12月6日(Sun)", thisYear.toFullDateText(pattern))
        // 曜日を省く日付では、前に付ける
        assertEquals("Sun, 12/6", thisYear.toDateText(DatePattern("[EEE yyyy/]M/d")))
    }

    /** 年は、期間の端に来る方に付ける */
    @Test
    fun tellsYearOfPeriod() {
        val inYear = LocalDate(2026, 1, 5)..LocalDate(2026, 1, 18)
        val acrossYears = LocalDate(2026, 12, 28)..LocalDate(2027, 1, 10)

        assertPeriods("Jan 5 – Jan 18, 2026", "Dec 28, 2026 – Jan 10, 2027", "MMM d[, yyyy]", inYear, acrossYears)
        assertPeriods("2026/1/5 – 1/18", "2026/12/28 – 2027/1/10", "[yyyy/]M/d", inYear, acrossYears)
        assertPeriods("2026-01-05 – 2026-01-18", "2026-12-28 – 2027-01-10", "yyyy-MM-dd", inYear, acrossYears)
    }

    private fun assertPeriods(
        inYear: String,
        acrossYears: String,
        pattern: String,
        vararg periods: LocalDateRange,
    ) = assertEquals(listOf(inYear, acrossYears), periods.map { it.toPeriodText(DatePattern(pattern)) })

    @Test
    fun padsMinutes() =
        assertEquals(listOf("9:05", "23:40"), listOf(LocalTime(9, 5), LocalTime(23, 40)).map { it.toMinuteText() })
}
