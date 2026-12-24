package dev.clomie.octavo.feature.pull

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LabelColorTest {
    @Test
    fun readsSixHexDigits() {
        for (hex in listOf("d73a4a", "D73A4A", "000000", "ffffff")) {
            assertNotNull(LabelColor.parse(hex), hex)
        }
    }

    @Test
    fun rejectsEveryOtherForm() {
        for (hex in listOf("", "fff", "#d73a4a", "-12345", "+12345", "ggg000", "d73a4a0", " d73a4a", "d73a4a\n")) {
            assertNull(LabelColor.parse(hex), "'$hex'")
        }
    }

    @Test
    fun brightensTextOfDarkColorOnDarkTheme() {
        // 明るさは約 0.363 で、しきい値 0.6 との差の分だけ、HSL の明度を上げる
        val style = style("d73a4a", isDark = true)

        assertColor(0xd73a4a, alpha = 0x2e, style.background)
        assertColor(0xeb9fa6, alpha = 0xff, style.content)
        assertColor(0xeb9fa6, alpha = 0x4d, style.border)
    }

    @Test
    fun keepsTextOfBrightColorOnDarkTheme() {
        val style = style("fbca04", isDark = true)

        assertColor(0xfbca04, alpha = 0xff, style.content)
    }

    @Test
    fun clampsLightnessOfVeryDarkBlue() {
        // 青は明るさが 0.07 で、明度を上げると 100% を超える。白で止める
        val style = style("0000ff", isDark = true)

        assertColor(0xffffff, alpha = 0xff, style.content)
    }

    @Test
    fun raisesVeryDarkColorToMiddleGrayOnDarkTheme() {
        val style = style("000000", isDark = true)

        assertColor(0x000000, alpha = 0x2e, style.background)
        assertColor(0x999999, alpha = 0xff, style.content)
    }

    @Test
    fun usesColorAsBackgroundOnLightTheme() {
        for (hex in listOf("d73a4a", "fbca04", "0000ff")) {
            assertColor(hex.toInt(16), alpha = 0xff, style(hex, isDark = false).background)
        }
    }

    @Test
    fun choosesWhiteOrBlackTextOnLightTheme() {
        assertColor(0xffffff, alpha = 0xff, style("d73a4a", isDark = false).content)
        assertColor(0xffffff, alpha = 0xff, style("0e8a16", isDark = false).content)
        assertColor(0x000000, alpha = 0xff, style("fbca04", isDark = false).content)
        assertColor(0x000000, alpha = 0xff, style("ffffff", isDark = false).content)
        assertColor(0xffffff, alpha = 0xff, style("000000", isDark = false).content)
    }

    @Test
    fun drawsBorderOnLightThemeOnlyForVeryBrightColor() {
        assertColor(0xbfbfbf, alpha = 0xff, style("ffffff", isDark = false).border)
        for (hex in listOf("d73a4a", "fbca04", "f9d0c4", "000000")) {
            assertTrue(style(hex, isDark = false).border.alpha == 0f, hex)
        }
    }

    private fun style(
        hex: String,
        isDark: Boolean,
    ) = checkNotNull(LabelColor.parse(hex)).style(isDark)

    /** 計算の丸めで 1 ずれてもよい */
    private fun assertColor(
        rgb: Int,
        alpha: Int,
        actual: Color,
    ) {
        val expected = (alpha shl 24) or rgb
        val argb = actual.toArgb()
        val gaps = (0..24 step 8).map { abs(((expected shr it) and 0xff) - ((argb shr it) and 0xff)) }
        assertTrue(gaps.all { it <= 1 }, "期待 ${expected.toUInt().toString(16)}、実際 ${argb.toUInt().toString(16)}")
    }
}
