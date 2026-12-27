package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class RefreshBoxTest {
    /** Material の丸の背景は、配色で決めなければ、アプリに無い紫がかった色になる */
    @Test
    fun usesColorOfApp() =
        runComposeUiTest {
            setContent {
                OctavoTheme(darkTheme = true) {
                    RefreshBox(isRefreshing = true, onRefresh = {}, Modifier.size(200.dp)) {}
                }
            }

            val pixels = onRoot().captureToImage().toPixelMap()
            val shown = (0 until pixels.height).map { pixels[pixels.width / 2, it] }.toSet()

            assertTrue(DarkOctavoColors.raised in shown, "$shown")
        }
}
