package dev.clomie.octavo

import android.os.Looper
import org.robolectric.Shadows.shadowOf
import java.time.Duration

internal actual fun passMainTime() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(STEP_MILLIS))

/** `waitUntil` が条件を確かめる間隔と、およそ同じ */
private const val STEP_MILLIS = 10L
