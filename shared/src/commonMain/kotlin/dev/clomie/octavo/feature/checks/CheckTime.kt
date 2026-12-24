package dev.clomie.octavo.feature.checks

import kotlin.time.Duration

/** 所要時間を `1:12` や `1:02:03` のように表す */
internal fun Duration.toClockText(): String {
    val total = inWholeSeconds.coerceAtLeast(0)
    val hours = total / SECONDS_PER_HOUR
    val minutes = total % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    val seconds = total % SECONDS_PER_MINUTE
    return if (hours > 0) "$hours:${minutes.twoDigits()}:${seconds.twoDigits()}" else "$minutes:${seconds.twoDigits()}"
}

private fun Long.twoDigits() = toString().padStart(2, '0')

/**
 * 実行中のチェックの進み具合を、0 から [MAX_PROGRESS] までの割合で表す。
 *
 * 前回より長くかかっているときも、終わった印にならないように、[MAX_PROGRESS] で止める。
 */
internal fun progressOf(
    elapsed: Duration,
    previous: Duration,
): Float {
    if (previous <= Duration.ZERO) return 0f
    return (elapsed / previous).toFloat().coerceIn(0f, MAX_PROGRESS)
}

private const val MAX_PROGRESS = 0.95f
private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3600
