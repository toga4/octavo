package dev.clomie.octavo

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.design.Text
import org.jetbrains.skia.Image
import org.jetbrains.skia.impl.Stats
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ScreenRendererTest {
    @BeforeTest
    fun startCounting() {
        Stats.allocated.clear()
        Stats.enabled = true
    }

    @AfterTest
    fun stopCounting() {
        Stats.enabled = false
    }

    /** 画面ごとに数百 MB を残すと、CI の実行マシンのメモリが足りなくなる */
    @Test
    fun releasesEveryImage() {
        renderScreen("renderer") { Text("Octavo") }

        assertEquals(0, Stats.allocated[Image::class.simpleName])
    }

    /** 横に送れる並びでは幅の上限が無く、`weight` を付けた文字の幅が 0 になる */
    @Test
    fun failsForHiddenText() {
        val failure =
            assertFailsWith<AssertionError> {
                renderScreen("renderer") {
                    Row(Modifier.horizontalScroll(rememberScrollState())) { Text("絞る", Modifier.weight(1f)) }
                }
            }

        assertContains(failure.message.orEmpty(), "絞る")
    }
}
