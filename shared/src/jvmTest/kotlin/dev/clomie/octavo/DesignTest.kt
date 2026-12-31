package dev.clomie.octavo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 画面のデザイン (`design`) を、アプリと同じ部品から組み立てていることを確かめる */
class DesignTest {
    private val pages =
        checkNotNull(File("../design").listFiles { it.name.endsWith(PAGE) }).associateWith { it.readText() }

    /** 見本ごとに書き写すと、大きさと余白がアプリの部品からずれる。部品を読み込む */
    @Test
    fun drawsSharedPartsOnce() {
        val drawn =
            SharedParts.mapValues { (_, look) ->
                pages
                    .filterValues { look.containsMatchIn(it) }
                    .keys
                    .map { it.name.removeSuffix(PAGE) }
                    .toSet()
            }

        assertEquals(SharedParts.keys.associateWith { it }, drawn)
    }

    /** アイコンは、アプリの `Glyph` と同じ形にする */
    @Test
    fun drawsSameGlyphsAsApp() {
        val glyphs = glyphsOf(File("src/commonMain/kotlin/dev/clomie/octavo/core/design/Glyph.kt").readText())
        val drawn = pages.mapValues { drawnIcons(it.value) }

        assertTrue(drawn.values.sumOf { it.size } > glyphs.size)
        assertEquals(emptyMap(), drawn.mapValues { it.value - glyphs.values.toSet() }.filterValues { it.isNotEmpty() })
        assertEquals(
            emptyList(),
            pages.values.flatMap { namedGlyphs(it) }.filter { (name, data) -> glyphs[name] != data },
        )
    }

    /** 部品が無いと、キャンバスではその場所が空になる */
    @Test
    fun importsExistingPages() {
        val names = pages.keys.map { it.name.removeSuffix(PAGE) }
        val imported = pages.values.flatMap { text -> Import.findAll(text).map { it.groupValues[1] } }

        assertTrue("TopBar" in imported)
        assertEquals(emptyList(), imported - names.toSet())
    }

    /** 渡し忘れた値は空になる。部品に渡し忘れると、部品だけを見せるための値が出て、画像を見ても気付きにくい */
    @Test
    fun givesValuesToHtml() {
        val missing = pages.mapValues { missingValues(it.value) }

        assertEquals(emptyMap(), missing.filterValues { it.isNotEmpty() })
        assertEquals(setOf("b"), missingValues("</helmet>{{a}}{{b}}</x-dc>\n    return { a: [{ b: 1 }] };"))
    }

    /** 見つけた語の色は、見本ごとに同じ計算を書き写す。キャンバスには、見本どうしで計算を共有する方法が無い */
    @Test
    fun marksFoundWordsInSameWay() {
        val copies = pages.values.flatMap { text -> Spot.findAll(text).map { it.value } }

        assertTrue(copies.size > 1)
        assertEquals(1, copies.toSet().size)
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
        const val GLYPH_SIZE = 24f
        const val EMPTY_ICON = "M0 0"
        const val LAST_RETURN = "\n    return {"

        /** 部品と、その部品だけが書く HTML */
        val SharedParts =
            mapOf(
                setOf("TopBar") to Regex("""aria-label="Back""""),
                setOf("SearchBar") to Regex("""aria-label="Close search""""),
                setOf("FindMover") to Regex("""aria-label="Next (?:match|error|\{\{kind\}\})""""),
                setOf("TabStrip") to Regex("""role="tab"""),
                setOf("SectionBar") to Regex("""aria-label="Main navigation""""),
                setOf("SegmentedChoice", "ChoicePill", "ChoiceLine") to Regex("""role="radio""""),
                // 種類は値で決めるため、部品の中にも、この文字列のままでは無い
                emptySet<String>() to Regex("""role="menuitem(?:radio)?"[^>]*width: 100%"""),
                // 高さ 30px の丸いボタンに、メニューが開くことを示す下向きの印が付いたもの
                setOf("MenuChip", "StateBadge") to
                    Regex("""min-height: 30px;[^>]*border-radius: 15px(?:(?!</button>|</a>)[\s\S])*M6 9l6 6 6-6"""),
                setOf("ViewButton") to Regex("""font: 600 13px(?:(?!</button>|</a>)[\s\S])*M6 9l6 6 6-6"""),
                // 選んだ行のバーにも、大きさの違う Edit のボタンがある
                setOf("PostCorner") to
                    Regex("""aria-label="(?:Edit" style="width: 36px|Comment actions")"""),
                setOf("TimeButton") to Regex("""Show date and time"""),
                setOf("ToggleChip") to
                    Regex(
                        """<button (?=[^>]*(?:aria-pressed|role="switch"))[^>]*min-height: 30px[^>]*border-radius: 15px""",
                    ),
                // コピーするものを足すボタンは、入と切が変わる別の部品である
                setOf("PillButton") to
                    Regex("""<(?:a|button)\b(?![^>]*aria-pressed)[^>]*min-height: 42px[^>]*border-radius: 21px"""),
            )
        val Spot = Regex("""(?s)const spot = .*?\n\};\n""")
        val Import = Regex("""<dc-import name="(\w+)"""")
        val Props = Regex("""data-props='[^']*'""")
        val Japanese = Regex("""[\p{IsHiragana}\p{IsKatakana}\p{IsHan}]""")

        /** `Glyph` の名前と、形を表す文字列 */
        fun glyphsOf(source: String): Map<String, String> =
            Regex("""\n {4}([A-Z]\w*)\(((?:\s*"[^"]*"(?: \+)?,?)+)\s*\)""").findAll(source).associate { entry ->
                val (name, data) = entry.destructured
                name to Regex("\"([^\"]*)\"").findAll(data).joinToString("") { it.groupValues[1] }
            }

        /** HTML が使う値のうち、`renderVals` の最後の `return` に無いもの。`...` で広げた値は、スクリプトのどこかに名前があればよい */
        fun missingValues(page: String): Set<String> {
            val html = page.substringAfter("</helmet>").substringBefore("</x-dc>")
            val script = page.substringAfter("</x-dc>")
            if (LAST_RETURN !in script) return emptySet()
            val values = outermost(script.substringAfterLast(LAST_RETURN))
            val items = Regex(""" as="(\w+)"""").findAll(html).map { it.groupValues[1] }.toSet()
            val used = Regex("""\{\{(\w+)""").findAll(html).map { it.groupValues[1] }.toSet()
            return (used - items - setOf("true", "false"))
                .filterNot { Regex("""(?<![\w.])$it\s*(?:[:,]|$)""").containsMatchIn(values) }
                .filterNot { "..." in values && Regex("""\b$it\b""").containsMatchIn(script) }
                .toSet()
        }

        /** オブジェクトの中身 [source] から、内側の括弧と文字列を除いたもの。閉じる括弧の後ろは読まない */
        fun outermost(source: String): String {
            var depth = 0
            return buildString {
                for (part in Regex(
                    """'(?:\\.|[^'\\])*'|"(?:\\.|[^"\\])*"|`(?:\\.|[^`\\])*`|.""",
                    RegexOption.DOT_MATCHES_ALL,
                ).findAll(source)) {
                    when (part.value) {
                        "(", "[", "{" -> depth++
                        ")", "]", "}" -> if (depth-- == 0) return@buildString
                        else -> if (depth == 0 && part.value.length == 1) append(part.value)
                    }
                }
            }.trim()
        }

        /** 24 マスに描くアイコンの形。はみ出すもの (ロゴと実行のグラフ) と、四角を並べた利用者の画像は除く */
        fun drawnIcons(page: String): Set<String> =
            Regex("""["'](M[\d.][\d.\sA-Za-z-]*)["']""")
                .findAll(page)
                .map { it.groupValues[1] }
                .filter { data -> Regex("""\d+(?:\.\d+)?""").findAll(data).all { it.value.toFloat() <= GLYPH_SIZE } }
                .filter { "v1h-" !in it && it != EMPTY_ICON }
                .toSet()

        /** 部品の `GLYPHS` にある、アイコンの名前と形 */
        fun namedGlyphs(page: String): List<Pair<String, String>> {
            val table =
                Regex("""const GLYPHS = \{(.*?)\}""", RegexOption.DOT_MATCHES_ALL).find(page) ?: return emptyList()
            return Regex("""(\w+): '([^']*)'""")
                .findAll(table.value)
                .map { it.groupValues[1] to it.groupValues[2] }
                .toList()
        }
    }
}
