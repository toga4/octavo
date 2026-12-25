package dev.clomie.octavo.core.download

import kotlin.math.roundToLong

/** バイト数を、読みやすい単位で表す。Android がダウンロードの通知に出す数とそろえ、1000 バイトを 1 kB とする */
fun fileSizeText(bytes: Long): String {
    if (bytes < UNIT) return "$bytes B"
    var value = bytes / UNIT.toDouble()
    var unit = 0
    // 999.95 は、四捨五入すると 1000.0 になる
    while (value >= UNIT - ROUNDING && unit < UNITS.lastIndex) {
        value /= UNIT
        unit++
    }
    val tenths = (value * TENTHS).roundToLong()
    return "${tenths / TENTHS}.${tenths % TENTHS} ${UNITS[unit]}"
}

private const val UNIT = 1000
private const val ROUNDING = 0.05
private const val TENTHS = 10
private val UNITS = listOf("kB", "MB", "GB")
