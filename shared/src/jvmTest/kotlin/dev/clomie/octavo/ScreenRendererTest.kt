package dev.clomie.octavo

import dev.clomie.octavo.core.design.Text
import org.jetbrains.skia.Image
import org.jetbrains.skia.impl.Stats
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
