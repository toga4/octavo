package dev.clomie.octavo.feature.repository

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.RepositoryRef
import kotlin.test.Test

/** Discussions と Projects を使うかは、見出しを読んだ後に分かる。タブが増えても、見ているタブを変えない */
@OptIn(ExperimentalTestApi::class)
class RepositoryTabsTest {
    private var state by mutableStateOf(RepositoryUiState(REF))

    @Test
    fun keepsSelectedTab() =
        runComposeUiTest {
            show(RepositoryTab.Overview)
            onNodeWithText("Discussions").assertDoesNotExist()
            onNodeWithText("Actions").performClick()

            state = RepositoryUiState(REF, HEAD.copy(discussions = 3))
            waitForIdle()

            onNodeWithText("In Actions").assertIsDisplayed()
            onNodeWithText("Discussions 3").assertExists()
        }

    /** 一覧の URL から開くと、見出しを読む前から、そのタブを見せる */
    @Test
    fun startsWithDiscussions() =
        runComposeUiTest {
            show(RepositoryTab.Discussions)
            onNodeWithText("In Discussions").assertIsDisplayed()

            state = RepositoryUiState(REF, HEAD.copy(discussions = 3))
            waitForIdle()

            onNodeWithText("In Discussions").assertIsDisplayed()
        }

    /** 開いたタブより前に並ぶはずのタブが増えても、開いたタブに留まる */
    @Test
    fun startsWithDiscussionsBesideProjects() =
        runComposeUiTest {
            show(RepositoryTab.Discussions)

            state = RepositoryUiState(REF, HEAD.copy(discussions = 3, hasProjects = true))
            waitForIdle()

            onNodeWithText("In Discussions").assertIsDisplayed()
            onNodeWithText("Projects").assertExists()
        }

    /** Discussions を使わないリポジトリの URL を開いても、別のタブに移らない */
    @Test
    fun staysWithoutDiscussions() =
        runComposeUiTest {
            show(RepositoryTab.Discussions)

            state = RepositoryUiState(REF, HEAD)
            waitForIdle()

            onNodeWithText("In Discussions").assertIsDisplayed()
        }

    private fun ComposeUiTest.show(tab: RepositoryTab) =
        setContent {
            OctavoTheme(darkTheme = true) {
                RepositoryScreen(
                    state,
                    onRetry = {},
                    onTogglePin = {},
                    onBack = {},
                    onSearch = {},
                    onShare = {},
                    onOpenInBrowser = {},
                    initialTab = tab,
                ) { shown, _, _ -> Text("In ${shown.name}") }
            }
        }

    private companion object {
        val REF = RepositoryRef("toga4", "octavo")
        val HEAD = RepositoryHead(REF, Actor("toga4", avatarUrl = null, isPerson = true), canWrite = true)
    }
}
