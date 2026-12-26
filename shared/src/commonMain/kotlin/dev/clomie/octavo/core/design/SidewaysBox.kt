package dev.clomie.octavo.core.design

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged

/**
 * 続いて並ぶ行の、横に送った量。
 *
 * 行はそれぞれ別の項目なので、行がこの値を共有し、どの行を送ってもすべての行が動くようにする。
 */
@Stable
class HorizontalOffset(
    initial: Float = 0f,
) {
    var value by mutableFloatStateOf(initial)
        private set

    /** いちばん長い行の幅 */
    internal var content = 0f
        private set
    private var viewport = 0f
    private val max get() = (content - viewport).coerceAtLeast(0f)

    val scrollable =
        ScrollableState { delta ->
            val previous = value
            val next = value - delta
            value = next.coerceIn(0f, max)
            // 差を計算し直すと丸めの誤差が出て、外側のページが、行が端に着いたとみなして勢いを止める
            if (value == next) delta else previous - value
        }

    /** [content] はいちばん長い行の幅、[viewport] は見えている幅 */
    fun updateBounds(
        content: Float,
        viewport: Float,
    ) {
        this.content = content
        this.viewport = viewport
        value = value.coerceAtMost(max)
    }

    /** 見せた行の幅が、それまでの行より長ければ、その端まで送れるようにする */
    internal fun include(line: Float) = updateBounds(maxOf(content, line), viewport)

    /** [start] から [end] までが見えていなければ、前の文も見える位置まで送る */
    fun reveal(
        start: Float,
        end: Float,
    ) {
        if (start < value || end > value + viewport) value = (start - viewport / 3).coerceIn(0f, max)
    }
}

/**
 * 折り返さない 1 行を、[offset] だけ横にずらして見せる。
 *
 * [contentWidth] は、いちばん長い行の幅 (px)。前もって測れなければ null にし、見せた行の中でいちばん長い行の端まで送れるようにする。
 */
@Composable
fun SidewaysBox(
    offset: HorizontalOffset,
    modifier: Modifier = Modifier,
    contentWidth: Float? = null,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { offset.updateBounds(contentWidth ?: offset.content, it.width.toFloat()) }
            .scrollable(offset.scrollable, Orientation.Horizontal),
    ) {
        Box(
            Modifier
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .graphicsLayer { translationX = -offset.value }
                .onSizeChanged { if (contentWidth == null) offset.include(it.width.toFloat()) },
        ) { content() }
    }
}
