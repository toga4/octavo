package dev.clomie.octavo.core.design

import androidx.compose.ui.graphics.isSpecified
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CodeThemeTest {
    /** 差分の追加と削除の背景と、選んだ行の背景の上でも、文字を読める */
    @Test
    fun drawsReadableCode() {
        for (colors in listOf(DarkOctavoColors, LightOctavoColors)) {
            for (theme in CodeTheme.choices(colors.isDark)) {
                val syntax = theme.on(colors)
                val used = with(syntax) { listOf(keyword, type, comment, function, string, number) }
                assertTrue(used.filter { it.isSpecified }.all { it.isReadableOn(colors) }, "$theme $syntax")
            }
        }
    }

    /** 初めの配色は、直さなくても読める */
    @Test
    fun keepsDefaultColors() {
        assertEquals(DarkSyntaxColors, CodeTheme.Octavo.on(DarkOctavoColors))
        assertEquals(LightSyntaxColors, CodeTheme.Octavo.on(LightOctavoColors))
        assertEquals(DarkOctavoColors, CodeThemes().colors(isDark = true))
    }

    @Test
    fun offersThemesForScreen() {
        assertTrue(CodeTheme.Dracula in CodeTheme.choices(isDark = true))
        assertTrue(CodeTheme.Dracula !in CodeTheme.choices(isDark = false))
        assertEquals(LightSyntaxColors, CodeTheme.Dracula.on(LightOctavoColors))
    }
}
