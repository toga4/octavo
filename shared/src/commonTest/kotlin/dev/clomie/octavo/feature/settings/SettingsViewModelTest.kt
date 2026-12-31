package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.design.CodeTheme
import dev.clomie.octavo.core.design.CodeThemes
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.settings.AppTheme
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.DisplaySize
import dev.clomie.octavo.core.settings.InboxSwipes
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.settings.Triage
import dev.clomie.octavo.core.time.DatePattern
import dev.clomie.octavo.core.time.TimePattern
import dev.clomie.octavo.fakeSession
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.serializer
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsViewModelTest : ViewModelTest() {
    private val session = fakeSession(FakeTokenStore("token-1"))
    private val displaySettings = savedFile(serializer<DisplaySettings>(), DisplaySettings())
    private val inboxSwipes = savedFile(serializer<InboxSwipes>(), InboxSwipes())

    @Test
    fun readsSystemSettingAgain() {
        var opensLinks = false
        val viewModel = SettingsViewModel(session, displaySettings, inboxSwipes, VERSION) { opensLinks }
        assertEquals(false, viewModel.state.value.opensLinks)
        assertEquals(VERSION, viewModel.state.value.version)

        opensLinks = true
        viewModel.refresh()

        assertEquals(true, viewModel.state.value.opensLinks)
    }

    @Test
    fun savesTheme() =
        runTest {
            val viewModel = SettingsViewModel(session, displaySettings, inboxSwipes, VERSION) { false }

            viewModel.selectTheme(AppTheme.Light)

            viewModel.state.first { it.display.theme == AppTheme.Light }
            assertEquals(AppTheme.Light, displaySettings.state.value.theme)
        }

    @Test
    fun savesSize() =
        runTest {
            val viewModel = SettingsViewModel(session, displaySettings, inboxSwipes, VERSION) { false }

            viewModel.selectSize(DisplaySize.Large)

            viewModel.state.first { it.display.size == DisplaySize.Large }
            assertEquals(DisplaySize.Large, displaySettings.state.value.size)
        }

    @Test
    fun savesPatterns() =
        runTest {
            val viewModel = SettingsViewModel(session, displaySettings, inboxSwipes, VERSION) { false }
            val display = DisplaySettings(datePattern = DatePattern("yyyy.MM.dd"), timePattern = TimePattern("HH.mm"))

            viewModel.selectDatePattern(display.datePattern)
            viewModel.selectTimePattern(display.timePattern)

            viewModel.state.first { it.display == display }
            assertEquals(display, displaySettings.state.value)
        }

    @Test
    fun savesDisplay() =
        runTest {
            val viewModel = SettingsViewModel(session, displaySettings, inboxSwipes, VERSION) { false }
            val display = DisplaySettings(lineDisplay = LineDisplay.Scroll, codeSize = 12)

            viewModel.selectLineDisplay(LineDisplay.Scroll)
            viewModel.stepCodeSize(1)

            viewModel.state.first { it.display == display }
            assertEquals(display, displaySettings.state.value)
        }

    @Test
    fun stepsCodeSizeForEveryPressInARow() =
        runTest {
            val viewModel = SettingsViewModel(session, displaySettings, inboxSwipes, VERSION) { false }

            repeat(3) { viewModel.stepCodeSize(1) }

            viewModel.state.first { it.display.codeSize == DisplaySettings().codeSize + 3 }
        }

    /** 暗い画面と明るい画面で、別の配色を選べる */
    @Test
    fun savesCodeThemes() =
        runTest {
            val viewModel = SettingsViewModel(session, displaySettings, inboxSwipes, VERSION) { false }

            viewModel.selectCodeTheme(CodeTheme.Dracula, isDark = true)
            viewModel.selectCodeTheme(CodeTheme.GitHub, isDark = false)

            val themes = CodeThemes(CodeTheme.Dracula, CodeTheme.GitHub)
            viewModel.state.first { it.display.codeThemes == themes }
            assertEquals(themes, displaySettings.state.value.codeThemes)
        }

    /** 左右を別々に選べ、同じ操作にもできる */
    @Test
    fun savesSwipes() =
        runTest {
            val viewModel = SettingsViewModel(session, displaySettings, inboxSwipes, VERSION) { false }
            assertEquals(InboxSwipes(Triage.MarkRead, Triage.Finish), viewModel.state.value.inboxSwipes)

            viewModel.selectSwipeRight(Triage.Unsubscribe)
            viewModel.selectSwipeLeft(Triage.Unsubscribe)

            val swipes = InboxSwipes(Triage.Unsubscribe, Triage.Unsubscribe)
            viewModel.state.first { it.inboxSwipes == swipes }
            assertEquals(swipes, inboxSwipes.state.value)
        }

    @Test
    fun signsOut() =
        runTest {
            session.restore()

            SettingsViewModel(session, displaySettings, inboxSwipes, VERSION) { false }.signOut()

            session.state.first { it is Session.State.SignedOut }
        }

    private companion object {
        const val VERSION = "0.1.202"
    }
}
