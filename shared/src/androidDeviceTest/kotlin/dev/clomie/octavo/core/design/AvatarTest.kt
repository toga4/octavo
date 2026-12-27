package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.clomie.octavo.core.github.Actor
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import kotlin.test.assertEquals

/** Android の標準の書体は、行の余白の多くを文字の上に入れる。頭文字が下に寄らないことを、エミュレータで確かめる */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class AvatarTest {
    @Test
    fun centersInitial() {
        val gaps = mutableMapOf<String, Float>()
        runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(DENSITY)) {
                    OctavoTheme(darkTheme = true) {
                        Row {
                            SIZES.forEach { (name, size) ->
                                Avatar(Actor(name, avatarUrl = null, isPerson = false), size = size.dp)
                            }
                        }
                    }
                }
            }
            SIZES.keys.forEach { name ->
                val pixels = onNodeWithContentDescription(name).captureToImage().toPixelMap()
                // 暗い配色では、文字だけが明るい
                val rows =
                    (0 until pixels.height).filter { y ->
                        (0 until pixels.width).any { x -> pixels[x, y].luminance() > TEXT_LUMINANCE }
                    }
                gaps[name] = (rows.first() + rows.last() + 1) / 2f - pixels.height / 2f
            }
        }

        assertEquals(SIZES.keys, gaps.keys)
        assertEquals(emptyMap(), gaps.filterValues { abs(it) > DENSITY / 2 })
    }

    private companion object {
        const val DENSITY = 3f
        const val TEXT_LUMINANCE = 0.4f

        /** 上下の端まで届く大文字で始まる名前と、アイコンの大きさ (dp) */
        val SIZES = mapOf("toga4" to 15, "hana-k" to 18, "nagi" to 40)
    }
}
