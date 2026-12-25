package dev.clomie.octavo.core.time

import kotlin.time.Duration

/** 所要時間を `1:12` や `1:02:03` のように表す */
fun Duration.toClockText(): String {
    val total = inWholeSeconds.coerceAtLeast(0)
    val hours = total / SECONDS_PER_HOUR
    val minutes = total % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val seconds = total % SECONDS_PER_MINUTE
    return if (hours > 0) "$hours:${minutes.twoDigits()}:${seconds.twoDigits()}" else "$minutes:${seconds.twoDigits()}"
}

private fun Long.twoDigits() = toString().padStart(2, '0')

private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3600
