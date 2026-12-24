package dev.clomie.octavo.core.text

/** UTF-16 で 2 つの Char に分かれる文字 (絵文字・`𠮷` など) の、最初の符号位置 */
private const val SUPPLEMENTARY_START = 0x10000
private const val HIGH_SURROGATE_START = 0xD800
private const val LOW_SURROGATE_START = 0xDC00
private const val SURROGATE_BITS = 10
private const val LOW_SURROGATE_MASK = 0x3FF

/** [index] から始まる文字の符号位置 */
internal fun String.codePointAtIndex(index: Int): Int {
    val first = this[index]
    if (!first.isHighSurrogate() || index + 1 >= length || !this[index + 1].isLowSurrogate()) return first.code
    return SUPPLEMENTARY_START + ((first.code - HIGH_SURROGATE_START) shl SURROGATE_BITS) +
        (this[index + 1].code - LOW_SURROGATE_START)
}

/** [index] の直前の文字の符号位置 */
internal fun String.codePointBefore(index: Int): Int =
    codePointAtIndex(if (splitsPair(index - 1)) index - 2 else index - 1)

/** 符号位置の文字 */
internal fun Int.codePointToString(): String {
    if (this < SUPPLEMENTARY_START) return toChar().toString()
    val offset = this - SUPPLEMENTARY_START
    val high = (HIGH_SURROGATE_START + (offset shr SURROGATE_BITS)).toChar()
    val low = (LOW_SURROGATE_START + (offset and LOW_SURROGATE_MASK)).toChar()
    return "$high$low"
}

/** 符号位置の文字が使う Char の数 */
internal fun Int.charCount(): Int = if (this >= SUPPLEMENTARY_START) 2 else 1

/** [index] が、2 つの Char に分かれた 1 文字の途中かどうか */
internal fun String.splitsPair(index: Int): Boolean =
    index in 1 until length && this[index - 1].isHighSurrogate() && this[index].isLowSurrogate()

/** 先頭から [length] 個までの Char を取る。2 つの Char に分かれた 1 文字は、途中で切らない */
internal fun String.takeWhole(length: Int): String {
    if (length >= this.length) return this
    return substring(0, if (splitsPair(length)) length - 1 else length)
}

/** 先頭の 1 文字。2 つの Char に分かれた文字も、1 文字として取る */
internal fun String.firstCharacter(): String = if (isEmpty()) "" else substring(0, codePointAtIndex(0).charCount())
