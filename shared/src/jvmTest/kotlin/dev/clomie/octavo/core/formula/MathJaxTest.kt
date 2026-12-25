package dev.clomie.octavo.core.formula

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** アプリに入れる MathJax を動かす。版を上げたときに、使い方が変わっていないことを確かめる */
class MathJaxTest {
    @Test
    fun measuresFormula() {
        val square = drawn("n^2")
        val fraction = drawn("\\frac{a}{b}", isBlock = true)

        assertTrue(square.width in 1f..1.3f, "$square")
        assertTrue(square.ascent in 0.8f..1f, "$square")
        assertTrue(square.descent in 0f..0.1f, "$square")
        assertTrue(fraction.descent > 0.6f, "$fraction")
    }

    @Test
    fun drawsEveryNotation() {
        for (source in Notations) assertContains(drawn(source).svg, "<svg", message = source)
    }

    /** 線の太さを決める MathJax の CSS を、アプリの SVG の部品は読まない */
    @Test
    fun writesLineStyleIntoElements() {
        val table = drawn("\\begin{array}{|c:c|} \\hline a & b \\\\ \\hline \\end{array}").svg

        assertContains(table, "stroke-width=\"70\"")
        assertContains(table, "stroke-dasharray")
        // 文字に付く太さ 0 の線を残すと、文字が太く見える
        assertTrue("stroke-width=\"0\"" !in table)
        assertContains(drawn("\\color{red}{\\cancel{x}}").svg, "stroke=\"red\"")
    }

    /** 入れ子の svg の枠で切り取らない部品では、伸びる括弧の中ほどが、上下の端からはみ出す */
    @Test
    fun clipsStretchedPieces() {
        val tall = "\\begin{array}{c} a \\\\ b \\\\ c \\\\ d \\end{array}"
        for (source in listOf("\\left( $tall \\right\\}", "\\sqrt{$tall}", "\\overbrace{abcdefghijklmnop}")) {
            val svg = drawn(source).svg

            assertEquals(1, Regex("<svg").findAll(svg).count(), source)
            assertContains(svg, "clip-path=\"url(#piece-0)\"", message = source)
        }
    }

    /** 書き方の誤りと、別の数式に影響する命令と、リンクを開く命令 */
    @Test
    fun refusesOthers() {
        for (source in listOf(
            "\\frac{a",
            "\\undefined{x}",
            "\\def\\x{y} \\x",
            "\\href{https://example.com}{x}",
            "\\require{html}",
        )) {
            assertEquals(FormulaResult.Failed, render(source), source)
        }
    }

    private fun drawn(
        source: String,
        isBlock: Boolean = false,
    ) = assertIs<FormulaResult.Drawn>(render(source, isBlock), source)

    private fun render(
        source: String,
        isBlock: Boolean = false,
    ) = runBlocking { MathJax.render(Formula(source, isBlock)) }

    companion object {
        /** MathJax の読み込みに時間がかかるため、すべてのテストで使い回す */
        val MathJax = FormulaRenderer(CoroutineScope(SupervisorJob())) { GraalScriptEngine() }

        private val Notations =
            listOf(
                "x \\in \\mathbb{R}",
                "\\mathcal{L} \\mathfrak{g} \\mathscr{F} \\mathbf{A} \\mathtt{code} \\mathsf{sans}",
                "\\begin{aligned} a &= b \\\\ c &= d \\end{aligned}",
                "\\begin{cases} 1 & x > 0 \\\\ 0 & \\text{それ以外} \\end{cases}",
                "\\left( \\begin{matrix} a \\\\ b \\\\ c \\\\ d \\\\ e \\end{matrix} \\right\\}",
                "\\underbrace{a + b}_{n} \\sqrt[3]{x} \\overline{AB} \\hat{x} \\vec{v} \\boxed{x}",
                "\\xrightarrow{abc} \\iff \\leadsto \\oint \\nabla \\partial \\hbar \\varnothing",
                "\\operatorname{argmin}_x f(x) \\quad \\bra{x} \\ket{y} \\boldsymbol{x}",
            )
    }
}
