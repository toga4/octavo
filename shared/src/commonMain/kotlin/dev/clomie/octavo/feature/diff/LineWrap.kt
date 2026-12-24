package dev.clomie.octavo.feature.diff

/**
 * 折り返した行。
 *
 * [text] は、元の文字の [breaks] の位置に、改行と [hanging] 個の空白を入れたもの。
 */
class WrappedText(
    source: String,
    private val breaks: List<Int>,
    private val hanging: Int,
) {
    val text: String =
        buildString {
            var start = 0
            for (position in breaks) {
                append(source, start, position)
                append('\n')
                repeat(hanging) { append(' ') }
                start = position
            }
            append(source, start, source.length)
        }

    /** 元の文字の範囲 [start] 以上 [end] 未満を、[text] の中の範囲に直す。折り返しをまたぐ範囲は分ける */
    fun ranges(
        start: Int,
        end: Int,
    ): List<IntRange> {
        val edges = listOf(start) + breaks.filter { it > start && it < end } + end
        return edges.zipWithNext { from, to ->
            val inserted = breaks.count { it <= from } * (hanging + 1)
            from + inserted until to + inserted
        }
    }
}

/**
 * 等幅の [source] を、1 行が [columns] 文字に収まるように折り返す。
 *
 * 文章の折り返しと違い、長い名前や記号の続く行でも右端に大きな空きを作らず、続きの行を元の字下げより深くする。
 */
fun wrapLine(
    source: String,
    columns: Int,
): WrappedText {
    val indent = source.indexOfFirst { it != ' ' }.coerceAtLeast(0)
    // 字下げの深い行でも、続きを書く幅が残るようにする
    val hanging = (indent + EXTRA_INDENT).coerceAtMost(columns / 2)
    val breaks = mutableListOf<Int>()
    var start = 0
    while (true) {
        val width = (if (start == 0) columns else columns - hanging).coerceAtLeast(MIN_COLUMNS)
        val end = source.endOfColumns(start, width)
        if (end == source.length) break
        // 字下げの空白の中では折り返さない
        val earliest = maxOf(start + (end - start) / 2, if (start == 0) indent + 1 else 0)
        val candidates = end downTo earliest
        start = candidates.firstOrNull { source.isWordBoundary(it) }
            ?: candidates.firstOrNull { source[it - 1] in BREAK_AFTER }
            ?: end
        breaks += start
    }
    return WrappedText(source, breaks, hanging)
}

/** 空白の後ろか、日本語などの全角の文字の間。句読点と閉じ括弧の前は除く */
private fun String.isWordBoundary(position: Int): Boolean =
    this[position - 1] == ' ' ||
        (this[position - 1].columns() == 2 && this[position] !in NO_BREAK_BEFORE)

/** [start] から [width] 文字分に収まる、最後の位置 */
private fun String.endOfColumns(
    start: Int,
    width: Int,
): Int {
    var used = 0
    var index = start
    while (index < length) {
        used += this[index].columns()
        if (used > width) return if (index > start) index else index + 1
        index++
    }
    return length
}

/** 半角を 1、全角を 2 と数えた幅 */
internal fun String.columns(): Int = sumOf { it.columns() }

private fun Char.columns(): Int = if (code < WIDE_START || this in HalfWidthKana) 1 else 2

private const val EXTRA_INDENT = 2
private const val MIN_COLUMNS = 8
private const val NO_BREAK_BEFORE = "、。，．」』）】ー"
private const val BREAK_AFTER = ",;.()[]{}<>/|&=:、。」）"

/** これより前の文字 (ラテン文字など) は半角の幅で描く */
private const val WIDE_START = 0x1100
private val HalfWidthKana = '\uFF61'..'\uFF9F'
