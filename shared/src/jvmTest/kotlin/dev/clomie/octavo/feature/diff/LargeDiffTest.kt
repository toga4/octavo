package dev.clomie.octavo.feature.diff

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.DiffSide
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertTrue

/** 大きい差分でも、見えている行だけを作ることを確かめる */
@OptIn(ExperimentalTestApi::class)
class LargeDiffTest {
    @Test
    fun wrap() = opensLastFile(LineDisplay.Wrap)

    @Test
    fun scroll() = opensLastFile(LineDisplay.Scroll)

    private fun opensLastFile(lineDisplay: LineDisplay) =
        runComposeUiTest {
            val state = DiffSamples.state(DiffSamples.large).copy(display = DisplaySettings(lineDisplay))
            val last = state.files.last()
            val line =
                last.content.rows
                    .filterIsInstance<DiffRow.Line>()
                    .last()
            val target = DiffPosition(last.file.path, DiffSide.After, line.line.newNumber)
            setContent {
                OctavoTheme {
                    DiffStage(state.copy(target = target), DiffSamples.talks(), onPerform = {})
                }
            }
            waitForOne(hasText(line.code.text.trim(), substring = true))

            val nodes = onAllNodes(!isRoot()).fetchSemanticsNodes().size
            assertTrue(nodes < 400, "$nodes 個の要素を作った")
        }
}
