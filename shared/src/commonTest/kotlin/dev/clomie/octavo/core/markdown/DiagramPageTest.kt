package dev.clomie.octavo.core.markdown

import androidx.compose.ui.graphics.Color
import dev.clomie.octavo.core.design.DarkOctavoColors
import dev.clomie.octavo.core.design.LightOctavoColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiagramPageTest {
    @Test
    fun givesOnlyFilesOfPage() {
        assertNotNull(DiagramPage.fileOf(DiagramPage.URL))
        assertNull(DiagramPage.fileOf("https://github.com/index.html"))
        assertNull(DiagramPage.fileOf("${DiagramPage.ORIGIN}.example.com/index.html"))
        assertNull(DiagramPage.fileOf("${DiagramPage.ORIGIN}/../font/hackgen_regular.ttf"))
        assertNull(DiagramPage.fileOf("file:///data/token"))
    }

    /** ページのスクリプトは、この名前で読む */
    @Test
    fun sendsRequest() =
        assertEquals(
            """{"source":"graph TD","theme":{"background":"#ffffff"},"isZoomable":true}""",
            DiagramRequest("graph TD", mapOf("background" to "#ffffff")).toMessage(isZoomable = true),
        )

    @Test
    fun acceptsOnlySize() {
        assertEquals(DiagramResult.Drawn(377, 726), DiagramResult.of("377 726"))

        for (message in listOf(null, "", "failed", "0 10", "377", "-1 5", "377 726 1", "100000 1", "1e3 5")) {
            assertEquals(DiagramResult.Failed, DiagramResult.of(message), message)
        }
    }

    /** 黄色は、利用者が付けた印だけに使う */
    @Test
    fun avoidsColorOfMark() {
        for (colors in listOf(DarkOctavoColors, LightOctavoColors)) {
            val theme = colors.toDiagramTheme()

            assertEquals(colors.background, theme.getValue("background").toColor())
            assertTrue(theme.values.none { it == "#f5c84b" })
        }
    }

    private fun String.toColor() = Color(0xFF000000 or removePrefix("#").toLong(radix = 16))
}
