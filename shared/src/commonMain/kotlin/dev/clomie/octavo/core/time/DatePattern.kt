package dev.clomie.octavo.core.time

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/** 日付の書式。[DateSymbol] を使う。`[ ]` で囲んだ部分は、今年の日付では省く */
@Serializable(DatePattern.Serializer::class)
data class DatePattern(
    /** [problemIn] が理由を返さない文 */
    override val text: String,
) : Pattern {
    init {
        val problem = problemIn(text)
        require(problem == null) { "$problem: $text" }
    }

    private val parts = partsOf(text)

    /** 年を、月と日より前に書く */
    internal val startsWithYear =
        parts.firstNotNullOf { part -> part.unit.takeIf { it != DateSymbol.Unit.DayOfWeek } } == DateSymbol.Unit.Year

    /** [isShort] なら、`[ ]` で囲んだ部分を省く */
    internal fun write(
        date: LocalDate,
        isShort: Boolean,
    ): String = partsFor(isShort).joinToString("") { it.symbol?.write(date) ?: it.text }

    /** 曜日も書く。書式に無ければ、前に付ける */
    internal fun writeWithDayName(
        date: LocalDate,
        isShort: Boolean,
    ): String {
        val text = write(date, isShort)
        val hasDayName = partsFor(isShort).any { it.symbol == DateSymbol.DayName }
        return if (hasDayName) text else "${DateSymbol.DayName.write(date)}, $text"
    }

    private fun partsFor(isShort: Boolean) = if (isShort) parts.filterNot { it.isOptional } else parts

    internal object Serializer : PatternSerializer<DatePattern>(
        "DatePattern",
        { if (problemIn(it) == null) DatePattern(it) else Default },
    )

    companion object {
        /** GitHub の Web と同じ書式 */
        val Default = DatePattern("MMM d[, yyyy]")

        /** 設定で、入力しなくても選べる書式 */
        val Presets =
            listOf(Default) + listOf("d MMM[ yyyy]", "[yyyy/]M/d", "yyyy/MM/dd", "yyyy-MM-dd").map(::DatePattern)

        /** [text] を書式として使えない理由。使えるなら null */
        fun problemIn(text: String): String? {
            if (!PairedBrackets.matches(text)) return "Unmatched bracket"
            val parts = partsOf(text)
            // 今年の日付でも、ほかの年の日付でも、どの日のことかが分かる書式だけを使う
            val always = parts.filterNot { it.isOptional }
            return unknownSymbolIn(tokensOf(text), DateSymbol.entries.map { it.letters }) ?: when {
                parts.none { it.unit == DateSymbol.Unit.Year } -> "Add a year"
                always.none { it.unit == DateSymbol.Unit.Month } -> "Add a month"
                always.none { it.unit == DateSymbol.Unit.Day } -> "Add a day"
                else -> null
            }
        }
    }
}

/** 設定で選んだ、日付の書式 */
val LocalDatePattern = staticCompositionLocalOf { DatePattern.Default }

/** 書式の中の、1 つの記号か、続けて書いたそのほかの文字 */
private class DatePart(
    val text: String,
    /** `[ ]` で囲んである */
    val isOptional: Boolean,
) {
    /** null なら、[text] をそのまま書く */
    val symbol = DateSymbol.entries.find { it.letters == text }
    val unit get() = symbol?.unit
}

private fun partsOf(text: String): List<DatePart> {
    var isOptional = false
    return buildList {
        for (token in tokensOf(text)) {
            when (token) {
                "[" -> isOptional = true
                "]" -> isOptional = false
                else -> add(DatePart(token, isOptional))
            }
        }
    }
}

/** 入れ子にせずに、開いた順に閉じた括弧 */
private val PairedBrackets = Regex("""[^\[\]]*(?:\[[^\[\]]*\][^\[\]]*)*""")
