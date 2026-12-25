package dev.clomie.octavo.core.time

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** 実行中のものの経過時間のために、[isTicking] の間は 1 秒ごとに時刻を進める */
@Composable
fun rememberNow(
    clock: Clock,
    isTicking: Boolean,
): State<Instant> =
    produceState(clock.now(), isTicking, clock) {
        value = clock.now()
        while (isTicking) {
            delay(1.seconds)
            value = clock.now()
        }
    }
