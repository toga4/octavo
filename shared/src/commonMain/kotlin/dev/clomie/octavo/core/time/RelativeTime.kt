package dev.clomie.octavo.core.time

import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** 経った時間を、いちばん大きい単位だけで表す */
fun Duration.toShortText(): String =
    when {
        this < 1.minutes -> "今"
        this < 1.hours -> "$inWholeMinutes 分"
        this < 1.days -> "$inWholeHours 時間"
        this < 7.days -> "$inWholeDays 日"
        this < 30.days -> "${inWholeDays / 7} 週間"
        this < 365.days -> "${inWholeDays / 30} か月"
        else -> "${inWholeDays / 365} 年"
    }

/** [toShortText] を、過ぎた時点を指す言い方にする */
fun Duration.toAgoText(): String = if (this < 1.minutes) toShortText() else "${toShortText()}前"
