package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.formula.Formula
import dev.clomie.octavo.core.formula.FormulaRenderer
import dev.clomie.octavo.core.formula.FormulaResult
import dev.clomie.octavo.core.formula.SandboxScriptEngine
import dev.clomie.octavo.saveAs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertIs

/** 数式を描く JavaScript の環境は、Robolectric に無いため、エミュレータで確かめる */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class SandboxFormulaTest {
    /** 文と並べた見た目を、`formula.png` に残す */
    @Test
    fun drawsFormulas() =
        runComposeUiTest {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val renderer = FormulaRenderer(CoroutineScope(SupervisorJob())) { SandboxScriptEngine.open(context) }
            val actions = MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers(formula = renderer))
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(2f)) {
                    OctavoTheme {
                        MarkdownView(
                            Blocks,
                            actions,
                            Modifier.background(OctavoTheme.colors.background).padding(8.dp),
                        )
                    }
                }
            }

            waitUntil(timeoutMillis = TIMEOUT_MILLIS) { Formulas.all { actions.formulas[it] != null } }
            for (formula in Formulas) {
                val _ = assertIs<FormulaResult.Drawn>(actions.formulas[formula], formula.source)
            }
            // 画像にする処理は、Compose の外で進む
            try {
                waitUntil(timeoutMillis = DRAWING_MILLIS) { Formulas.all { isDrawn(it) } }
            } finally {
                onRoot().captureToImage().asAndroidBitmap().saveAs("formula.png")
            }
        }

    /** 文字の縁がなめらかなら、文字と背景の間の濃さの画素がある */
    private fun ComposeUiTest.isDrawn(formula: Formula): Boolean {
        val pixels = onNodeWithContentDescription(formula.source).captureToImage().toPixelMap()
        return pixels.buffer.distinct().size > SHADES
    }

    private companion object {
        const val TIMEOUT_MILLIS = 30_000L
        const val DRAWING_MILLIS = 15_000L
        const val SHADES = 16

        val Formulas =
            listOf(
                Formula("O(n)", isBlock = false),
                Formula("\\frac{a}{b}", isBlock = false),
                Formula("f(x) = \\begin{cases} 1 & x > 0 \\\\ 0 & \\text{それ以外} \\end{cases}", isBlock = true),
                Formula(
                    "\\left( \\begin{array}{c|c} a & b \\\\ \\hline c & d \\\\ e & f \\\\ g & h \\end{array} \\right) \\cancel{x}",
                    isBlock = true,
                ),
            )

        /** 本文と同じく、GitHub が返す HTML から読む */
        val Blocks =
            readMarkdown(
                "<p>1 行の計算は ${Formulas[0].toHtml()} で、分数 ${Formulas[1].toHtml()} が入っても、x と H の下の端がそろう。</p>" +
                    Formulas.filter { it.isBlock }.joinToString("") { "<p>${it.toHtml()}</p>" },
            )

        fun Formula.toHtml(): String {
            val text = source.replace("&", "&amp;").replace(">", "&gt;")
            val (name, mark) = if (isBlock) "js-display-math" to "$$" else "js-inline-math" to "$"
            return "<math-renderer class=\"$name\">$mark$text$mark</math-renderer>"
        }
    }
}
