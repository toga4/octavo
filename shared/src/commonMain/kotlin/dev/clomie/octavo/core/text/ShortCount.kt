package dev.clomie.octavo.core.text

/** star の数のような大きい数を、GitHub の Web と同じく「2.6k」の形で短く書く */
fun Int.toShortCount(): String {
    if (this < THOUSAND) return "$this"
    val thousands = tenthsOf(THOUSAND)
    return if (thousands < MAX_TENTHS) "${thousands.toDecimal()}k" else "${tenthsOf(MILLION).toDecimal()}m"
}

/** [unit] を 1 としたときの大きさを 10 倍し、四捨五入した数 */
private fun Int.tenthsOf(unit: Int): Int = (this + unit / (TEN * 2)) / (unit / TEN)

/** 100 より小さい数だけ、小数第 1 位を書く */
private fun Int.toDecimal(): String =
    when {
        this >= HUNDRED * TEN -> "${(this + TEN / 2) / TEN}"
        this % TEN == 0 -> "${this / TEN}"
        else -> "${this / TEN}.${this % TEN}"
    }

private const val TEN = 10
private const val HUNDRED = 100
private const val THOUSAND = 1_000
private const val MILLION = 1_000_000

/** これより大きいと、`k` で書いた数が 4 桁になる */
private const val MAX_TENTHS = 9_995
