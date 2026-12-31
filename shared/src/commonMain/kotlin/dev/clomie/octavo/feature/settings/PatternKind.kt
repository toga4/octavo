package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.core.time.DatePattern
import dev.clomie.octavo.core.time.DateSymbol
import dev.clomie.octavo.core.time.Pattern
import dev.clomie.octavo.core.time.TimePattern
import dev.clomie.octavo.core.time.TimeSymbol
import dev.clomie.octavo.core.time.toShortDateText
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** 設定で選ぶ書式の種類。日付と時刻で、選べる書式と例が違う */
internal sealed interface PatternKind<P : Pattern> {
    val title: String
    val presets: List<P>

    /** [examplesOf] の見出し */
    val headings: List<String>

    /** 使える記号と、それで書けるもの */
    val symbols: List<Pair<String, String>>

    fun examplesOf(pattern: P): List<String>

    /** [text] を書式として使えない理由。使えるなら null */
    fun problemIn(text: String): String?

    /** [problemIn] が理由を返さない [text] から、書式を作る */
    fun read(text: String): P
}

/** 今年とほかの年の日付を例にする */
internal class DateFormat(
    private val today: LocalDate,
) : PatternKind<DatePattern> {
    /** 0 で埋めるかどうかが分かるように、1 桁の月と日にする */
    private val thisYear = LocalDate(today.year, 3, 5)
    private val lastYear = LocalDate(today.year - 1, 11, 30)

    override val title = "Date format"
    override val presets = DatePattern.Presets
    override val headings = listOf("This year", "Other years")
    override val symbols =
        DateSymbol.entries.map { it.letters to it.write(thisYear) } + ("[ ]" to "Only for other years")

    override fun examplesOf(pattern: DatePattern) =
        listOf(thisYear, lastYear).map { it.toShortDateText(today, pattern) }

    override fun problemIn(text: String) = DatePattern.problemIn(text)

    override fun read(text: String) = DatePattern(text)
}

/** 午前と午後の時刻を例にする */
internal data object TimeFormat : PatternKind<TimePattern> {
    private val examples = listOf(LocalTime(9, 5, 30), LocalTime(14, 5, 30))

    override val title = "Time format"
    override val presets = TimePattern.Presets
    override val headings = listOf("Morning", "Afternoon")
    override val symbols =
        TimeSymbol.entries.map { symbol ->
            symbol.letters to examples.map(symbol::write).distinct().joinToString()
        }

    override fun examplesOf(pattern: TimePattern) = examples.map(pattern::write)

    override fun problemIn(text: String) = TimePattern.problemIn(text)

    override fun read(text: String) = TimePattern(text)
}
