package dev.clomie.octavo.core.time

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.datetime.LocalDate
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * 日付の書式。[DateSymbol] と、そのまま書く文字を並べる。`[ ]` で囲んだ部分は、今年の日付では省く。
 *
 * kotlinx-datetime の `byUnicodePattern` は、月と曜日の名前を書けず、一部を省いて書くこともできない。
 */
@Serializable(DatePattern.Serializer::class)
data class DatePattern(
    /** [problemIn] が理由を返さない文 */
    val text: String,
) {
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

    /** 書式として読めない文が保存されていても、ほかの設定は残るように、初めの書式にする */
    internal object Serializer : KSerializer<DatePattern> {
        override val descriptor = PrimitiveSerialDescriptor("DatePattern", PrimitiveKind.STRING)

        override fun deserialize(decoder: Decoder): DatePattern {
            val text = decoder.decodeString()
            return if (problemIn(text) == null) DatePattern(text) else Default
        }

        override fun serialize(
            encoder: Encoder,
            value: DatePattern,
        ) = encoder.encodeString(value.text)
    }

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
            val unknown = parts.find { it.symbol == null && Letters.matches(it.text) }
            if (unknown != null) return "Unknown symbol: ${unknown.text}"
            // 今年の日付でも、ほかの年の日付でも、どの日のことかが分かる書式だけを使う
            val always = parts.filterNot { it.isOptional }
            return when {
                parts.none { it.unit == DateSymbol.Unit.Year } -> "Add a year"
                always.none { it.unit == DateSymbol.Unit.Month } -> "Add a month"
                always.none { it.unit == DateSymbol.Unit.Day } -> "Add a day"
                else -> null
            }
        }
    }
}

/** 設定で選んだ書式 */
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
        for (token in Token.findAll(text)) {
            when (token.value) {
                "[" -> isOptional = true
                "]" -> isOptional = false
                else -> add(DatePart(token.value, isOptional))
            }
        }
    }
}

/** 入れ子にせずに、開いた順に閉じた括弧 */
private val PairedBrackets = Regex("""[^\[\]]*(?:\[[^\[\]]*][^\[\]]*)*""")

/** 同じ英字の並びか、括弧か、そのほかの文字の並び */
private val Token = Regex("""([A-Za-z])\1*|[\[\]]|[^A-Za-z\[\]]+""")
private val Letters = Regex("[A-Za-z]+")
