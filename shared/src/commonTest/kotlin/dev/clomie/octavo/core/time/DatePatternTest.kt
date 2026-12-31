package dev.clomie.octavo.core.time

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DatePatternTest {
    private val date = LocalDate(2026, 3, 5)

    @Test
    fun writesPresets() =
        assertEquals(
            listOf(
                "Mar 5" to "Mar 5, 2026",
                "5 Mar" to "5 Mar 2026",
                "3/5" to "2026/3/5",
                "2026/03/05" to "2026/03/05",
                "2026-03-05" to "2026-03-05",
            ),
            DatePattern.Presets.map { it.write(date, isShort = true) to it.write(date, isShort = false) },
        )

    @Test
    fun writesAllSymbols() =
        assertEquals(
            "2026 26 Mar 03 3 05 5 Thu",
            DatePattern(DateSymbol.entries.joinToString(" ") { it.letters }).write(date, isShort = false),
        )

    @Test
    fun tellsProblem() =
        assertEquals(
            mapOf(
                "yy.M.d" to null,
                "yyyy年M月d日" to null,
                "" to "Add a year",
                "M/d" to "Add a year",
                "yyyy/d" to "Add a month",
                "yyyy/M" to "Add a day",
                // 今年の日付で、月や日を省く
                "yyyy[/M]/d" to "Add a month",
                "yyyy/M[/d]" to "Add a day",
                "YYYY-MM-DD" to "Unknown symbol: YYYY",
                "yyy/M/d" to "Unknown symbol: yyy",
                "[yyyy/M/d" to "Unmatched bracket",
                "yyyy]/M/d" to "Unmatched bracket",
                "[[yyyy]/]M/d" to "Unmatched bracket",
            ),
            listOf(
                "yy.M.d",
                "yyyy年M月d日",
                "",
                "M/d",
                "yyyy/d",
                "yyyy/M",
                "yyyy[/M]/d",
                "yyyy/M[/d]",
                "YYYY-MM-DD",
                "yyy/M/d",
                "[yyyy/M/d",
                "yyyy]/M/d",
                "[[yyyy]/]M/d",
            ).associateWith { DatePattern.problemIn(it) },
        )

    @Test
    fun refusesProblem() {
        assertFailsWith<IllegalArgumentException> { DatePattern("M/d") }
    }

    @Test
    fun savesAsText() {
        val pattern = DatePattern("yyyy.MM.dd")
        val saved = Json.encodeToString(pattern)

        assertEquals("\"yyyy.MM.dd\"", saved)
        assertEquals(pattern, Json.decodeFromString(saved))
    }

    /** 書式を読めないだけで、ほかの設定まで失わないようにする */
    @Test
    fun readsUnknownTextAsDefault() = assertEquals(DatePattern.Default, Json.decodeFromString("\"QQQ yyyy\""))
}
