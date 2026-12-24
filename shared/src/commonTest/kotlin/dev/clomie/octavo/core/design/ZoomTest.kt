package dev.clomie.octavo.core.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals

class ZoomTest {
    private val size = IntSize(100, 200)

    @Test
    fun keepsTouchedPoint() {
        val zoom = Zoom()

        zoom.zoomTo(2f, Offset(60f, 120f), size)

        // 中央からの距離が 2 倍になった分だけ、逆へずれる
        assertEquals(Offset(-10f, -20f), zoom.offset)
    }

    @Test
    fun staysInsideEdges() {
        val zoom = Zoom()

        zoom.moveBy(Offset(30f, 30f), size)
        assertEquals(0f, zoom.offset.getDistance())

        zoom.zoomTo(3f, Offset(50f, 100f), size)
        zoom.moveBy(Offset(1000f, -1000f), size)
        assertEquals(Offset(100f, -200f), zoom.offset)

        // 縮めたときに、端より先が見えない所まで戻る
        zoom.zoomTo(0.5f, Offset(50f, 100f), size)
        assertEquals(1f, zoom.scale)
        assertEquals(0f, zoom.offset.getDistance())
    }
}
