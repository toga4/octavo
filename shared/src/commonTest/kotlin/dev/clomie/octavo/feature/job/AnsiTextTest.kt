package dev.clomie.octavo.feature.job

import kotlin.test.Test
import kotlin.test.assertEquals

class AnsiTextTest {
    @Test
    fun readsColorsAndBold() {
        assertEquals(
            listOf(
                AnsiRun("a ", null, isBold = false),
                AnsiRun("b", AnsiColor.Red, isBold = true),
                AnsiRun("c", AnsiColor.Red, isBold = false),
                AnsiRun("d", null, isBold = false),
                AnsiRun("e", AnsiColor.Green, isBold = false),
            ),
            readAnsi("a $ESC[1;31mb$ESC[22mc$ESC[39md$ESC[92me"),
        )
    }

    @Test
    fun resetsWithEmptyCode() {
        assertEquals(
            listOf(AnsiRun("a", AnsiColor.Blue, isBold = false), AnsiRun("b", null, isBold = false)),
            readAnsi("$ESC[34ma$ESC[mb"),
        )
    }

    /** 256 色の番号を、太字や標準の色の番号と読み違えない */
    @Test
    fun skipsExtendedColors() {
        assertEquals(
            listOf(AnsiRun("ab", null, isBold = false), AnsiRun("c", null, isBold = true)),
            readAnsi("$ESC[38;5;1ma$ESC[48;2;31;32;1mb$ESC[38;5;196;1mc"),
        )
    }

    @Test
    fun dropsOtherSequences() {
        assertEquals(listOf(AnsiRun("ab", null, isBold = false)), readAnsi("a$ESC[2K$ESC[?25l$ESC[1Gb"))
        assertEquals(emptyList(), readAnsi(""))
    }

    private companion object {
        const val ESC = "\u001B"
    }
}
