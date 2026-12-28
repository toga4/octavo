package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals

/** 画面全体の大きさ。Android では、別の窓の中で大きさが端末の値に戻るため、JVM と Robolectric の両方で確かめる */
@OptIn(ExperimentalTestApi::class)
abstract class DisplayScaleTest {
    /** 余白と文字を、同じ割合で大きくする */
    @Test
    fun scalesSpaceAndText() =
        runComposeUiTest {
            val (base, scaled) = densities { it() }

            assertEquals(with(base) { 10.dp.toPx() } * SCALE, with(scaled) { 10.dp.toPx() })
            assertEquals(with(base) { 10.sp.toPx() } * SCALE, with(scaled) { 10.sp.toPx() })
        }

    @Test
    fun scalesMenu() = assertScaled { content -> MenuPanel(isOpen = true, onClose = {}) { content() } }

    @Test
    fun scalesSheet() = assertScaled { content -> BottomSheet(onClose = {}) { content() } }

    @Test
    fun scalesDialog() = assertScaled { content -> FullScreenDialog(onClose = {}, content) }

    private fun assertScaled(window: @Composable (@Composable () -> Unit) -> Unit) =
        runComposeUiTest {
            val (base, scaled) = densities(window)

            assertEquals(base.density * SCALE, scaled.density)
        }

    /** 大きくする前の密度と、[window] の中の密度 */
    private fun ComposeUiTest.densities(window: @Composable (@Composable () -> Unit) -> Unit): Pair<Density, Density> {
        var base: Density? = null
        var scaled: Density? = null
        setContent {
            OctavoTheme {
                base = LocalDensity.current
                Scaled(SCALE) { Box { window { scaled = LocalDensity.current } } }
            }
        }
        waitForIdle()
        return checkNotNull(base) to checkNotNull(scaled)
    }

    private companion object {
        const val SCALE = 1.25f
    }
}
