package dev.clomie.octavo.core.design

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.test.assertEquals

/** 端末の標準の書体は、英数字と日本語で別の書体に分かれている。並べた文字がずれないことを、エミュレータで確かめる */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class TextFontTest {
    @Test
    fun alignsLatinWithJapanese() {
        var measured = emptyMap<String, Pair<Float, Float>>()
        runComposeUiTest {
            setContent {
                OctavoTheme {
                    val measurer = rememberTextMeasurer()
                    val type = OctavoTheme.type
                    val styles =
                        mapOf("title" to type.title, "item" to type.item, "label" to type.label, "meta" to type.meta)
                    measured =
                        styles.mapValues { (_, style) ->
                            measurer.measure("octavo", style).firstBaseline to
                                measurer.measure("3 時間前", style).firstBaseline
                        }
                }
            }
            waitForIdle()
        }

        assertEquals(4, measured.size)
        assertEquals(emptyMap(), measured.filterValues { (latin, japanese) -> abs(latin - japanese) > 1f })
    }
}
