package dev.clomie.octavo.core.time

import kotlinx.datetime.LocalTime

/** [TimePattern] で、時刻のどこを書くかを表す記号 */
enum class TimeSymbol(
    val letters: String,
    internal val unit: Unit,
    private val read: (LocalTime) -> String,
) {
    PaddedHour("HH", Unit.Hour, { it.hour.padded(2) }),
    Hour("H", Unit.Hour, { "${it.hour}" }),
    PaddedHalfDayHour("hh", Unit.HalfDayHour, { it.halfDayHour.padded(2) }),
    HalfDayHour("h", Unit.HalfDayHour, { "${it.halfDayHour}" }),
    Minute("mm", Unit.Minute, { it.minute.padded(2) }),
    Second("ss", Unit.Second, { it.second.padded(2) }),
    HalfDay("a", Unit.HalfDay, { if (it.hour < HALF_DAY) "AM" else "PM" }),
    ;

    fun write(time: LocalTime): String = read(time)

    internal enum class Unit {
        Hour,

        /** 午前と午後に分けて、1 から 12 までで数える時 */
        HalfDayHour,
        Minute,
        Second,

        /** 午前か午後か */
        HalfDay,
    }
}

/** 0 時と 12 時は、12 と書く */
private val LocalTime.halfDayHour get() = (hour + HALF_DAY - 1) % HALF_DAY + 1

private const val HALF_DAY = 12
