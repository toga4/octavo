package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.stage
import org.jetbrains.skia.Bitmap
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals

class GlyphTest {
    /** 使わないアイコンを残さない */
    @Test
    fun usesEveryGlyph() {
        val sources =
            File("src/commonMain")
                .walk()
                .filter { it.extension == "kt" }
                .joinToString("\n") { it.readText() }

        assertEquals(emptyList(), Glyph.entries.filterNot { Regex("""\bGlyph\.${it.name}\b""") in sources })
    }

    /**
     * 上下に寄ったアイコンは、文字と並べたときにずれて見える。
     *
     * 上の端と下の端の真ん中が枠の中心にあっても、線が片側に多いと、寄って見える。そのため、線の重心も合わせて見る。
     */
    @Test
    fun centersEveryGlyph() {
        val gaps = mutableMapOf<Glyph, Float>()
        stage(
            content = {
                FlowRow(maxItemsInEachRow = GLYPHS_IN_ROW) {
                    Glyph.entries.forEach { GlyphIcon(it, null, size = GLYPH_SIZE.dp, tint = Color.White) }
                }
            },
        ) {
            frame { image ->
                Bitmap.makeFromImage(image).use { bitmap ->
                    Glyph.entries.forEachIndexed { index, glyph ->
                        val left = index % GLYPHS_IN_ROW * GLYPH_PIXELS
                        val top = index / GLYPHS_IN_ROW * GLYPH_PIXELS
                        gaps[glyph] = bitmap.gapOf(left, top)
                    }
                }
            }
        }

        // 円と線を、ほかの状態の印と同じ位置にそろえるもの
        val aligned = setOf(Glyph.Branch, Glyph.Draft, Glyph.Running)
        assertEquals(emptyMap(), gaps.filter { (glyph, gap) -> glyph !in aligned && abs(gap) > ALLOWED_GAP })
    }

    /** 枠の中心から、端の真ん中と重心の平均までの距離。アイコンの 24 x 24 の座標で返し、下に寄っていれば正になる */
    private fun Bitmap.gapOf(
        left: Int,
        top: Int,
    ): Float {
        val rows =
            (0..<GLYPH_PIXELS).flatMap { y ->
                val inked = (0..<GLYPH_PIXELS).count { x -> getColor(left + x, top + y) and 0xFF > INK }
                List(inked) { y }
            }
        val center = (rows.first() + rows.last()) / 2f
        return ((center + rows.average().toFloat() + 1) / GLYPH_PIXELS - 1) * VIEWPORT / 2
    }

    private companion object {
        const val GLYPHS_IN_ROW = 8
        const val GLYPH_SIZE = 48

        /** 画像は、1 dp を 2 画素で描く */
        const val GLYPH_PIXELS = GLYPH_SIZE * 2
        const val VIEWPORT = 24
        const val INK = 130
        const val ALLOWED_GAP = 0.5f
    }
}
