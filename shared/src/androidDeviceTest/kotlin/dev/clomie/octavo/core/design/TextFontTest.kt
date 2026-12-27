package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.clomie.octavo.saveAs
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.test.assertEquals

/** 標準の書体は、英数字と日本語で別の書体に分かれている。並べた文字と行がずれないことを、エミュレータで確かめる */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class TextFontTest {
    private var layouts = emptyMap<String, Pair<TextLayoutResult, TextLayoutResult>>()

    @Test
    fun alignsLatinWithJapanese() {
        measure()

        // 0.5 dp までのずれは、見分けられない
        val gaps = layouts.mapValues { (_, it) -> it.first.firstBaseline - it.second.firstBaseline }
        assertEquals(emptyMap(), gaps.filterValues { abs(it) > DENSITY / 2 })
    }

    @Test
    fun keepsLineHeightInJapanese() {
        measure()

        // 上下の余白を整数の画素に丸めるため、1 dp に満たない違いは残る
        val heights = layouts.mapValues { (_, it) -> it.first.size.height to it.second.size.height }
        assertEquals(emptyMap(), heights.filterValues { (latin, japanese) -> abs(latin - japanese) >= DENSITY })
    }

    /** 並べたアイコンとずれて見えないように、字の中心を行の中心に書く */
    @Test
    fun centersText() {
        val gaps = mutableMapOf<String, Float>()
        runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(DENSITY)) {
                    OctavoTheme {
                        val type = OctavoTheme.type
                        val styles = listOf(type.title, type.item, type.body, type.label, type.meta, type.metaCode)
                        Column {
                            styles.forEach { style ->
                                listOf("HN0", "3 時間前").forEach { text ->
                                    val name = "$text ${style.fontSize} ${style.fontWeight}"
                                    Text(
                                        text,
                                        Modifier.readBaseline { gaps[name] = it - style.centeredBaseline() },
                                        style,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            waitForIdle()
        }

        assertEquals(12, gaps.size)
        assertEquals(emptyMap(), gaps.filterValues { abs(it) > DENSITY / 2 })
    }

    /** 書いた文字のベースラインを [onRead] に渡す (px) */
    private fun Modifier.readBaseline(onRead: (Float) -> Unit) =
        layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            onRead(placeable[FirstBaseline].toFloat())
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }

    /** 字の中心が行の中心にあるときの、ベースラインの位置 (px) */
    private fun TextStyle.centeredBaseline() = (lineHeight.value / 2 + fontSize.value * CENTER_HEIGHT) * DENSITY

    /** 並べた文字の見た目を、`text.png` に残す */
    @Test
    fun savesSample() =
        runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(2f)) {
                    OctavoTheme {
                        val type = OctavoTheme.type
                        Column(Modifier.background(OctavoTheme.colors.background).padding(8.dp)) {
                            Sample("toga4", type.label, "3 時間前", type.meta)
                            Sample("octavo #42", type.meta, "8 分", type.meta)
                            Sample("DiffLine.kt", type.label, "Files changed", type.label)
                            Text("標準の書体で書く PR の本文。折り返した行の間も、英数字だけの行と同じだけ空く。", style = type.body)
                        }
                    }
                }
            }
            onRoot().captureToImage().asAndroidBitmap().saveAs("text.png")
        }

    @Composable
    private fun Sample(
        latin: String,
        latinStyle: TextStyle,
        japanese: String,
        japaneseStyle: TextStyle,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon(Glyph.Tag, null, size = 13.dp)
            Text(latin, style = latinStyle)
            GlyphIcon(Glyph.Issue, null, size = 13.dp)
            Text(japanese, style = japaneseStyle, color = OctavoTheme.colors.subtle)
        }
    }

    /** エミュレータは画素が粗く、小さなずれが分からないため、実機と同じ細かさで測る */
    private fun measure() {
        runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(DENSITY)) {
                    OctavoTheme {
                        val measurer = rememberTextMeasurer()
                        val type = OctavoTheme.type
                        val styles =
                            mapOf(
                                "title" to type.title,
                                "heading" to type.heading,
                                "item" to type.item,
                                "body" to type.body,
                                "label" to type.label,
                                "meta" to type.meta,
                            )
                        layouts =
                            styles.mapValues { (_, style) ->
                                measurer.measure("octavo", style) to measurer.measure("3 時間前", style)
                            }
                    }
                }
            }
            waitForIdle()
        }
        assertEquals(6, layouts.size)
    }

    private companion object {
        const val DENSITY = 3f
    }
}
