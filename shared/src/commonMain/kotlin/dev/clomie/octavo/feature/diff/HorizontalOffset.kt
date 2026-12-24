package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue

/**
 * 1 つのファイルの、横に送った量。
 *
 * 行はそれぞれ別の項目なので、同じファイルの行がこの値を共有し、どの行を送ってもファイル全体が動くようにする。
 */
@Stable
class HorizontalOffset {
    var value by mutableFloatStateOf(0f)
        private set
    private var max = 0f

    val scrollable =
        ScrollableState { delta ->
            val previous = value
            value = (value - delta).coerceIn(0f, max)
            previous - value
        }

    /** [content] はいちばん長い行の幅、[viewport] は見えている幅 */
    fun updateBounds(
        content: Float,
        viewport: Float,
    ) {
        max = (content - viewport).coerceAtLeast(0f)
        value = value.coerceAtMost(max)
    }
}

/** ファイルごとの [HorizontalOffset] */
@Stable
class HorizontalOffsets {
    private val offsets = mutableMapOf<String, HorizontalOffset>()

    fun of(path: String): HorizontalOffset = offsets.getOrPut(path, ::HorizontalOffset)
}
