package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.text.charCount
import dev.clomie.octavo.core.text.codePointAtIndex
import dev.clomie.octavo.core.text.codePointBefore
import dev.clomie.octavo.core.text.splitsPair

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

    /** [text] の中で、折り返しのために入れた改行と空白の範囲 */
    val inserted: List<IntRange> =
        breaks.mapIndexed { index, position ->
            val start = position + index * (hanging + 1)
            start until start + hanging + 1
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
        val candidates = (end downTo earliest).filter { source.canBreakAt(it) }
        start = candidates.firstOrNull { source.isWordBoundary(it) }
            ?: candidates.firstOrNull { source[it - 1] in BREAK_AFTER }
            ?: end
        breaks += start
    }
    return WrappedText(source, breaks, hanging)
}

/** 2 つの Char に分かれた 1 文字の途中と、幅の無い文字 (結合文字) の前では、折り返さない */
private fun String.canBreakAt(position: Int): Boolean =
    position >= length || (!splitsPair(position) && codePointAtIndex(position).columns() > 0)

/** 空白の後ろか、日本語などの全角の文字の間。句読点と閉じ括弧の前は除く */
private fun String.isWordBoundary(position: Int): Boolean =
    this[position - 1] == ' ' ||
        (codePointBefore(position).columns() == 2 && this[position] !in NO_BREAK_BEFORE)

/** [start] から [width] 文字分に収まる、最後の位置 */
private fun String.endOfColumns(
    start: Int,
    width: Int,
): Int {
    var used = 0
    var index = start
    while (index < length) {
        val codePoint = codePointAtIndex(index)
        val next = index + codePoint.charCount()
        used += codePoint.columns()
        if (used > width) return if (index > start) index else next
        index = next
    }
    return length
}

/** 半角を 1、全角を 2 と数えた幅。結合文字は 0 と数える */
internal fun String.columns(): Int {
    var total = 0
    var index = 0
    while (index < length) {
        val codePoint = codePointAtIndex(index)
        total += codePoint.columns()
        index += codePoint.charCount()
    }
    return total
}

/**
 * 同梱の等幅の書体 (M PLUS 1 Code) が描く幅を、半角 1・全角 2 で数える。
 *
 * 書体を測ると、かな・漢字は全角、ラテン文字・記号の多くは半角、結合文字は幅が無い。
 * 書体に無い文字 (矢印・絵文字など) は、代わりの書体が描くため、幅を測れない。
 * 実際より広く数えると早めに折り返すだけで済み、狭く数えると行が右端からはみ出すため、[WIDE_START] 以上を全角と数える。
 * `FontWidthTest` が、書体の幅と食い違わないことを確かめる。
 */
internal fun Int.columns(): Int =
    when {
        ZeroWidth.any { this in it } -> 0
        this < WIDE_START || HalfWidth.any { this in it } -> 1
        else -> 2
    }

private const val EXTRA_INDENT = 2
private const val MIN_COLUMNS = 8
private const val NO_BREAK_BEFORE = "、。，．」』）】ー"
private const val BREAK_AFTER = ",;.()[]{}<>/|&=:、。」）"

/** これより前の文字 (ラテン文字など) は半角の幅で描く */
private const val WIDE_START = 0x1100

/** 結合文字 (アクセント・濁点) */
private val ZeroWidth = listOf(0x0300..0x036F, 0x3099..0x309A)

/** [WIDE_START] 以上で、半角の幅で描く文字 */
private val HalfWidth =
    listOf(
        // ベトナム語などのラテン文字
        0x1E00..0x1EFF,
        // 句読点・単位・通貨・数学記号。書体にある文字だけで、矢印や図形は含まない
        0x2010..0x2011,
        0x2013..0x2014,
        0x2018..0x201A,
        0x201C..0x201E,
        0x2020..0x2022,
        0x2026..0x2026,
        0x2028..0x2029,
        0x2030..0x2030,
        0x2039..0x203A,
        0x2044..0x2044,
        0x2070..0x2070,
        0x2074..0x2074,
        0x20A1..0x20A1,
        0x20A3..0x20A4,
        0x20A6..0x20A7,
        0x20A9..0x20A9,
        0x20AB..0x20AD,
        0x20B1..0x20B2,
        0x20B5..0x20B5,
        0x20B9..0x20BA,
        0x20BC..0x20BD,
        0x2116..0x2116,
        0x2122..0x2122,
        0x2212..0x2212,
        0x2215..0x2215,
        0x2219..0x2219,
        0x2248..0x2248,
        0x2260..0x2260,
        0x2264..0x2265,
        // 罫線とブロック
        0x2500..0x259F,
        // 全角の空白は、書体では半角の幅で描く
        0x3000..0x3000,
        // 声調を表すラテン文字の記号
        0xA789..0xA789,
        // 半角のカタカナ
        0xFF61..0xFF9F,
    )
