package dev.clomie.octavo.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.installImages
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AvatarTest {
    /** 画像の透けた所に、読み込みを待つ間の頭文字を残さない */
    @Test
    fun hidesInitialBehindTransparentImage() {
        installImages(color = 0) { "logo" in it }

        assertTrue(colorsOf("https://example.com/missing.png").size > 1)
        assertEquals(setOf(Color.White), colorsOf("https://example.com/logo.png"))
    }

    /** アイコンの角を除いた、真ん中に描いた色 */
    private fun colorsOf(url: String): Set<Color> {
        var colors = emptySet<Color>()
        runComposeUiTest {
            setContent { OctavoTheme(darkTheme = false) { Avatar(Actor("nagi", url, isPerson = false), size = 40.dp) } }
            waitForIdle()
            val pixels = onNodeWithContentDescription("nagi").captureToImage().toPixelMap()
            val middle = pixels.width / 4 until pixels.width * 3 / 4
            colors = middle.flatMap { x -> middle.map { y -> pixels[x, y] } }.toSet()
        }
        return colors
    }
}
