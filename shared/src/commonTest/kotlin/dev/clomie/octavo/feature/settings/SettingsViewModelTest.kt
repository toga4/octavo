package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsViewModelTest : ViewModelTest() {
    private val session = Session(FakeTokenStore("token-1"))
    private val displaySettings = savedFile(serializer<DisplaySettings>(), DisplaySettings())

    @Test
    fun readsSystemSettingAgain() {
        var opensLinks = false
        val viewModel = SettingsViewModel(session, displaySettings) { opensLinks }
        assertEquals(false, viewModel.state.value.opensLinks)

        opensLinks = true
        viewModel.refresh()

        assertEquals(true, viewModel.state.value.opensLinks)
    }

    @Test
    fun savesDisplay() =
        runTest {
            val viewModel = SettingsViewModel(session, displaySettings) { false }
            val display = DisplaySettings(lineDisplay = LineDisplay.Scroll, codeSize = 12)

            viewModel.selectLineDisplay(LineDisplay.Scroll)
            viewModel.stepCodeSize(1)

            viewModel.state.first { it.display == display }
            assertEquals(display, displaySettings.state.value)
        }

    @Test
    fun stepsCodeSizeForEveryPressInARow() =
        runTest {
            val viewModel = SettingsViewModel(session, displaySettings) { false }

            repeat(3) { viewModel.stepCodeSize(1) }

            viewModel.state.first { it.display.codeSize == DisplaySettings().codeSize + 3 }
        }

    @Test
    fun signsOut() =
        runTest {
            session.restore()

            SettingsViewModel(session, displaySettings) { false }.signOut()

            session.state.first { it is Session.State.SignedOut }
        }
}
