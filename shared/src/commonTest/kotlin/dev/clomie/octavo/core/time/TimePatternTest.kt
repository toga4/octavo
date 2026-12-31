package dev.clomie.octavo.core.time

import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TimePatternTest {
    @Test
    fun writesPresets() =
        assertEquals(
            listOf(listOf("9:05", "14:05"), listOf("09:05", "14:05"), listOf("9:05 AM", "2:05 PM")),
            TimePattern.Presets.map { listOf(LocalTime(9, 5), LocalTime(14, 5)).map(it::write) },
        )

    @Test
    fun writesAllSymbols() =
        assertEquals(
            "15 15 03 3 04 09 PM",
            TimePattern(TimeSymbol.entries.joinToString(" ") { it.letters }).write(LocalTime(15, 4, 9)),
        )

    /** 0 時と 12 時は、0 ではなく 12 と書く */
    @Test
    fun countsHalfDayFromTwelve() =
        assertEquals(
            listOf("12:00 AM", "1:00 AM", "11:00 AM", "12:00 PM", "1:00 PM", "11:00 PM"),
            listOf(0, 1, 11, 12, 13, 23).map { TimePattern("h:mm a").write(LocalTime(it, 0)) },
        )

    @Test
    fun tellsProblem() =
        assertEquals(
            listOf(null, null, "Add an hour", "Add minutes", "Add AM or PM", "Unknown symbol: MM"),
            listOf("H時mm分", "ah:mm:ss", "mm", "HH", "h:mm", "HH:MM").map { TimePattern.problemIn(it) },
        )

    @Test
    fun refusesProblem() {
        assertFailsWith<IllegalArgumentException> { TimePattern("h:mm") }
    }

    @Test
    fun savesAsText() {
        val pattern = TimePattern("HH.mm")
        val saved = Json.encodeToString(pattern)

        assertEquals("\"HH.mm\"", saved)
        assertEquals(pattern, Json.decodeFromString(saved))
        assertEquals(TimePattern.Default, Json.decodeFromString("\"h:mm\""))
    }
}
