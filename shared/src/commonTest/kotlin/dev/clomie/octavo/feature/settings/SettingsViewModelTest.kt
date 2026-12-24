package dev.clomie.octavo.feature.settings

import dev.clomie.octavo.FakeTokenStore
import dev.clomie.octavo.ViewModelTest
import dev.clomie.octavo.core.github.Session
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class SettingsViewModelTest : ViewModelTest() {
    private val session = Session(FakeTokenStore("token-1"))

    @Test
    fun readsSystemSettingAgain() {
        var opensLinks = false
        val viewModel = SettingsViewModel(session) { opensLinks }
        assertEquals(false, viewModel.state.value.opensLinks)

        opensLinks = true
        viewModel.refresh()

        assertEquals(true, viewModel.state.value.opensLinks)
    }

    @Test
    fun signsOut() =
        runTest {
            session.restore()

            SettingsViewModel(session) { false }.signOut()

            assertIs<Session.State.SignedOut>(session.state.value)
        }
}
