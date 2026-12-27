package dev.clomie.octavo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 画面のデザイン (`design`) を、アプリと同じ部品から組み立てていることを確かめる */
class DesignTest {
    private val pages =
        checkNotNull(File("../design").listFiles { it.name.endsWith(PAGE) }).associateWith { it.readText() }

    /** 見本ごとに書き写すと、ボタンの幅と余白がずれる。`TopBar` を読み込む */
    @Test
    fun placesBackButtonInOneBar() {
        val placed = pages.filterValues { BACK_BUTTON in it }.keys.map { it.name }

        assertEquals(listOf("TopBar$PAGE"), placed)
    }

    /** 部品が描くアイコンは、アプリの `Glyph` と同じ形にする */
    @Test
    fun drawsSameGlyphsAsApp() {
        val glyphs = glyphsOf(File("src/commonMain/kotlin/dev/clomie/octavo/core/design/Glyph.kt").readText())
        val drawn = pages.values.flatMap { drawnGlyphs(it) }

        assertTrue(drawn.isNotEmpty())
        assertEquals(emptyList(), drawn.filter { (name, data) -> glyphs[name] != data })
    }

    /** 部品が無いと、キャンバスではその場所が空になる */
    @Test
    fun importsExistingPages() {
        val names = pages.keys.map { it.name.removeSuffix(PAGE) }
        val imported = pages.values.flatMap { text -> Import.findAll(text).map { it.groupValues[1] } }

        assertTrue("TopBar" in imported)
        assertEquals(emptyList(), imported - names.toSet())
    }

    /** 書いていない見本は、キャンバスの決まっていない場所に出る */
    @Test
    fun listsAllPagesOnCanvas() {
        val canvas = File("../design/canvas.json").readText()

        assertEquals(emptyList(), pages.keys.map { it.name }.filter { "\"$it\": {" !in canvas })
    }

    /** `data-props` の値は、`Component` の値と照らす。文言だけを変えると、キャンバスで何も選ばれなくなる */
    @Test
    fun choosesFromEnglishValues() {
        val japanese =
            pages.filterValues { text ->
                Props
                    .find(text)
                    ?.value
                    .orEmpty()
                    .contains(Japanese)
            }

        assertEquals(emptyList(), japanese.keys.map { it.name })
        assertTrue(Japanese in """data-props='{"flow":{"default":"すべて"}}'""")
    }

    private companion object {
        const val PAGE = ".dc.html"
        const val BACK_BUTTON = "aria-label=\"Back\""
        val Import = Regex("""<dc-import name="(\w+)"""")
        val Props = Regex("""data-props='[^']*'""")
        val Japanese = Regex("""[\p{IsHiragana}\p{IsKatakana}\p{IsHan}]""")

        /** `Glyph` の名前と、形を表す文字列 */
        fun glyphsOf(source: String): Map<String, String> =
            Regex("""\n {4}([A-Z]\w*)\(((?:\s*"[^"]*"(?: \+)?,?)+)\s*\)""").findAll(source).associate { entry ->
                val (name, data) = entry.destructured
                name to Regex("\"([^\"]*)\"").findAll(data).joinToString("") { it.groupValues[1] }
            }

        /** 部品の `GLYPHS` にある、アイコンの名前と形 */
        fun drawnGlyphs(page: String): List<Pair<String, String>> {
            val table =
                Regex("""const GLYPHS = \{(.*?)\}""", RegexOption.DOT_MATCHES_ALL).find(page) ?: return emptyList()
            return Regex("""(\w+): '([^']*)'""")
                .findAll(table.value)
                .map { it.groupValues[1] to it.groupValues[2] }
                .toList()
        }
    }
}
