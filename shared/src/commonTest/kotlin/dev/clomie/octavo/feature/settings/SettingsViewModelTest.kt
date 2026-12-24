package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.storage.JsonFile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class SettingsViewModelTest : ViewModelTest() {
    private val session = Session(FakeTokenStore("token-1"))
    private val displaySettings =
        JsonFile(FakeFileSystem(), "/data".toPath(), "display.json", serializer<DisplaySettings>(), DisplaySettings())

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

            viewModel.stepCodeSize(1)
            viewModel.stepCodeSize(1)
            viewModel.stepCodeSize(-1)
            viewModel.stepCodeSize(1)
            // 保存は順に進むため、この保存が終わるときには、前の保存も終わっている
            displaySettings.update { it }

            assertEquals(DisplaySettings().codeSize + 2, displaySettings.state.value.codeSize)
            assertEquals(DisplaySettings().codeSize + 2, viewModel.state.value.display.codeSize)
        }

    @Test
    fun signsOut() =
        runTest {
            session.restore()

            SettingsViewModel(session, displaySettings) { false }.signOut()

            assertIs<Session.State.SignedOut>(session.state.value)
        }
}
