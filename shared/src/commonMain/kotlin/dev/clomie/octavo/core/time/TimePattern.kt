package dev.clomie.octavo.core.time

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.datetime.LocalTime
import kotlinx.serialization.Serializable

/** 時刻の書式。[TimeSymbol] を使う */
@Serializable(TimePattern.Serializer::class)
data class TimePattern(
    /** [problemIn] が理由を返さない文 */
    override val text: String,
) : Pattern {
    init {
        val problem = problemIn(text)
        require(problem == null) { "$problem: $text" }
    }

    private val tokens = tokensOf(text)

    fun write(time: LocalTime): String = tokens.joinToString("") { symbolOf(it)?.write(time) ?: it }

    internal object Serializer : PatternSerializer<TimePattern>(
        "TimePattern",
        { if (problemIn(it) == null) TimePattern(it) else Default },
    )

    companion object {
        val Default = TimePattern("H:mm")

        /** 設定で、入力しなくても選べる書式 */
        val Presets = listOf(Default) + listOf("HH:mm", "h:mm a").map(::TimePattern)

        /** [text] を書式として使えない理由。使えるなら null */
        fun problemIn(text: String): String? {
            val tokens = tokensOf(text)
            val units = tokens.mapNotNull { symbolOf(it)?.unit }
            // 1 日のうちの、どの時刻のことかが分かる書式だけを使う
            return unknownSymbolIn(tokens, TimeSymbol.entries.map { it.letters }) ?: when {
                TimeSymbol.Unit.Hour !in units && TimeSymbol.Unit.HalfDayHour !in units -> "Add an hour"
                TimeSymbol.Unit.Minute !in units -> "Add minutes"
                TimeSymbol.Unit.Hour !in units && TimeSymbol.Unit.HalfDay !in units -> "Add AM or PM"
                else -> null
            }
        }

        private fun symbolOf(token: String) = TimeSymbol.entries.find { it.letters == token }
    }
}

/** 設定で選んだ、時刻の書式 */
val LocalTimePattern = staticCompositionLocalOf { TimePattern.Default }
