package dev.clomie.octavo.feature.job

/** 同じ色と太さで続く文字 */
data class AnsiRun(
    val text: String,
    val color: AnsiColor?,
    val isBold: Boolean,
)

/** 端末の 8 色 */
enum class AnsiColor { Black, Red, Green, Yellow, Blue, Magenta, Cyan, White }

/**
 * 端末の色の記号を含む [line] を、色と太さごとに分ける。色を表さない記号は捨てる。
 *
 * 256 色と 24 ビットの色は、背景に合わせて読みやすい色を選べないため、標準の色として扱う。
 */
internal fun readAnsi(line: String): List<AnsiRun> {
    val runs = mutableListOf<AnsiRun>()
    var style = AnsiStyle()
    var start = 0

    fun add(text: String) {
        if (text.isEmpty()) return
        val last = runs.lastOrNull()
        if (last != null && last.color == style.color && last.isBold == style.isBold) {
            runs[runs.lastIndex] = last.copy(text = last.text + text)
        } else {
            runs += AnsiRun(text, style.color, style.isBold)
        }
    }
    for (match in Escape.findAll(line)) {
        add(line.substring(start, match.range.first))
        if (match.groupValues[2] == "m") style = style.with(match.groupValues[1])
        start = match.range.last + 1
    }
    add(line.substring(start))
    return runs
}

private data class AnsiStyle(
    val color: AnsiColor? = null,
    val isBold: Boolean = false,
) {
    /** `1;31` のような、`;` で区切った番号の並びを、順に適用する */
    fun with(codes: String): AnsiStyle {
        var style = this
        val numbers = codes.split(';').map { it.toIntOrNull() ?: 0 }.iterator()
        while (numbers.hasNext()) {
            val code = numbers.next()
            style =
                when (code) {
                    0 -> AnsiStyle()
                    1 -> style.copy(isBold = true)
                    22 -> style.copy(isBold = false)
                    in 30..37 -> style.copy(color = AnsiColor.entries[code - 30])
                    in 90..97 -> style.copy(color = AnsiColor.entries[code - 90])
                    EXTENDED_COLOR -> style.copy(color = null).also { numbers.skipColor() }
                    EXTENDED_BACKGROUND -> style.also { numbers.skipColor() }
                    39 -> style.copy(color = null)
                    else -> style
                }
        }
        return style
    }

    /** `5;番号` か `2;赤;緑;青` を読み飛ばす */
    private fun Iterator<Int>.skipColor() {
        if (!hasNext()) return
        val count = if (next() == RGB) 3 else 1
        repeat(count) {
            if (hasNext()) {
                val _ = next()
            }
        }
    }

    private companion object {
        const val EXTENDED_COLOR = 38
        const val EXTENDED_BACKGROUND = 48
        const val RGB = 2
    }
}

private val Escape = Regex("""\u001B\[([0-9;?]*)[ -/]*([@-~])""")
