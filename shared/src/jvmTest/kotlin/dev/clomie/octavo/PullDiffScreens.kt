package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.feature.diff.CommitSamples
import dev.clomie.octavo.feature.diff.DiffSamples
import dev.clomie.octavo.feature.diff.DiffUiState
import dev.clomie.octavo.feature.diff.NoteAction
import dev.clomie.octavo.feature.diff.finding
import dev.clomie.octavo.feature.diff.select
import kotlin.test.Test

/** PR の見出しと、差分のタブを合わせた画面 */
class PullDiffScreens {
    @Test
    fun whole() = render("pull-diff")

    @Test
    fun light() = render("pull-diff-light", darkTheme = false)

    @Test
    fun folded() = render("pull-diff-folded") { swipe(fromY = 700f, toY = 300f) }

    @Test
    fun foldedWithTitle() =
        render("pull-diff-folded-title") {
            swipe(fromY = 700f, toY = 300f)
            swipe(fromY = 500f, toY = 580f)
        }

    /** 行を選ぶと、書いている間は、見出しをタブだけにする */
    @Test
    fun noting() = render("pull-diff-note") { press(ROW_X, ROW_Y) }

    /** 探している間は、題名を隠し、検索欄とタブを残す */
    @Test
    fun finding() = render("pull-diff-find", initial.finding("rowColor"))

    @Test
    fun commit() = render("pull-diff-commit", with(CommitSamples) { state().inPull() })

    /** 差分から概要へ、指で動かしている途中。見出しは動かない。横に動いているため、文字の左端は確かめない */
    @Test
    fun swiping() =
        stage(content = { Diff(initial.copy(display = DisplaySettings(LineDisplay.Scroll))) }) {
            advance(960)
            drag(fromX = 60f, toX = 240f, ROW_Y)
            save("pull-diff-swiping")
        }

    private fun render(
        name: String,
        initial: DiffUiState = this.initial,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) { Diff(initial) }

    @Composable
    private fun Diff(initial: DiffUiState) {
        var state by remember { mutableStateOf(initial) }
        PullDiffStage(
            state,
            DiffSamples.talks(TalkSamples.inDiff),
            onPerform = { if (it is NoteAction.SelectLine) state = state.select(it.path, it.row) },
        )
    }

    private val initial get() = DiffSamples.state(DiffSamples.files)

    private companion object {
        /** 選ぶ行の位置 */
        const val ROW_X = 250f
        const val ROW_Y = 653f
    }
}
