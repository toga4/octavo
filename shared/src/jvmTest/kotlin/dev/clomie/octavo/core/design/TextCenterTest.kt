package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.clomie.octavo.stage
import org.jetbrains.skia.Bitmap
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals

/** アイコンと文字を行の中心にそろえて並べたときに、ずれて見えないことを、描いた画素で確かめる */
class TextCenterTest {
    @Test
    fun centersText() {
        val gaps = mutableMapOf<String, Float>()
        lateinit var styles: Map<String, TextStyle>
        stage(
            content = {
                val type = OctavoTheme.type
                styles =
                    mapOf(
                        "title" to type.title,
                        "heading" to type.heading,
                        "item" to type.item,
                        "body" to type.body,
                        "label" to type.label,
                        "meta" to type.meta,
                        "code" to type.code(12.sp),
                        "metaCode" to type.metaCode,
                    )
                Column {
                    styles.values.forEach { style ->
                        Row { Samples.forEach { Cell { Text(it, style = style) } } }
                    }
                }
            },
        ) {
            advance(SETTLE_MILLIS)
            frame { image ->
                Bitmap.makeFromImage(image).use { bitmap ->
                    styles.keys.forEachIndexed { row, style ->
                        Samples.forEachIndexed { column, text ->
                            gaps["$style $text"] = bitmap.gapInCell(row, column)
                        }
                    }
                }
            }
        }

        assertEquals(styles.size * Samples.size, gaps.size)
        assertEquals(emptyMap(), gaps.filterValues { abs(it) > ALLOWED_GAP })
    }

    /** 入力欄の文字は、書く前に見せる文と同じ高さに書く */
    @Test
    fun centersTextInField() {
        val gaps = mutableListOf<Float>()
        stage(
            content = {
                Column {
                    Cell { SearchField(rememberTextFieldState(Samples.first()), hint = "") }
                    Cell { SearchField(rememberTextFieldState(), hint = Samples.first()) }
                }
            },
        ) {
            advance(SETTLE_MILLIS)
            frame { image ->
                Bitmap.makeFromImage(image).use { bitmap ->
                    gaps += listOf(0, 1).map { bitmap.gapInCell(it, column = 0, from = FIELD_START) }
                }
            }
        }

        assertEquals(gaps[1], gaps[0])
        assertEquals(emptyList(), gaps.filter { abs(it) > ALLOWED_GAP })
    }

    /** 24 x 24 の枠の中で上下に寄っていると、文字と並べたときにずれて見える */
    @Test
    fun centersGlyphs() {
        lateinit var gaps: Map<Glyph, Float>
        stage(content = {}) {
            gaps =
                Glyph.entries.associateWith {
                    it.path
                        .getBounds()
                        .center.y - VIEWPORT / 2
                }
        }

        assertEquals(emptyMap(), gaps.filterValues { abs(it) > ALLOWED_GLYPH_GAP })
    }

    @Composable
    private fun Cell(content: @Composable () -> Unit) =
        Box(Modifier.width(CELL_WIDTH.dp).height(CELL_HEIGHT.dp), contentAlignment = Alignment.CenterStart) {
            content()
        }

    /** 描いた文字の中心が、枠の中心よりどれだけ低いか (dp) */
    private fun Bitmap.gapInCell(
        row: Int,
        column: Int,
        from: Int = 0,
    ): Float {
        val top = row * CELL_HEIGHT * SCALE
        val columns = (column * CELL_WIDTH + from) * SCALE..<(column + 1) * CELL_WIDTH * SCALE
        val background = getColor(width - 1, height - 1)
        val inked = (0..<CELL_HEIGHT * SCALE).filter { y -> columns.any { getColor(it, top + y) isFar background } }
        return (inked.first() + inked.last() + 1 - CELL_HEIGHT * SCALE) / 2f / SCALE
    }

    /** 文字の縁の薄い画素を、数えない */
    private infix fun Int.isFar(other: Int): Boolean =
        listOf(0, 8, 16).sumOf { abs((this shr it and 0xFF) - (other shr it and 0xFF)) } > INK

    private companion object {
        /** 上の端から下の端までの中心が、字の中心になる文字 */
        val Samples = listOf("HN0", "国日版")
        const val SETTLE_MILLIS = 500L
        const val SCALE = 2
        const val CELL_WIDTH = 100
        const val CELL_HEIGHT = 40

        /** 検索の欄の、左端のアイコンの右 */
        const val FIELD_START = 22
        const val VIEWPORT = 24f
        const val INK = 120

        /** 見分けられないずれ (dp)。画素に丸めるため、0 にはならない */
        const val ALLOWED_GAP = 0.5f
        const val ALLOWED_GLYPH_GAP = 1f
    }
}
