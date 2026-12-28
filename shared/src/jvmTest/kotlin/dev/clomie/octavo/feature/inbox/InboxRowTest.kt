package dev.clomie.octavo.feature.inbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.StateLook
import dev.clomie.octavo.core.design.color
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.settings.InboxSwipes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class InboxRowTest {
    private var isSelected by mutableStateOf<Boolean?>(null)

    /** 何を選んでいるかが分かるように、状態のアイコンを残す。選び始めたときに、指の下の行の中身も動かさない */
    @Test
    fun keepsStateWhileSelecting() =
        runComposeUiTest {
            show()
            val before = places()

            for (next in listOf(false, true)) {
                isSelected = next
                waitForIdle()
                assertEquals(before, places(), "$next")
            }
        }

    private fun ComposeUiTest.places() =
        listOf(
            onNodeWithContentDescription("Merged", useUnmergedTree = true),
            onNodeWithText(TITLE, useUnmergedTree = true),
        ).map { it.getBoundsInRoot() }

    private fun ComposeUiTest.show() =
        setContent {
            OctavoTheme {
                InboxRow(
                    InboxItem(
                        "1",
                        InboxSubject(RepositoryRef("nagi", "web"), SubjectKind.Pull, TITLE, number = 1, ""),
                        Actor("nagi", avatarUrl = null, isPerson = false),
                        reason = "mention",
                        isUnread = true,
                        NOW,
                    ),
                    SubjectDetail({ StateLook("Merged", PullState.Merged.glyph, PullState.Merged.color(it)) }),
                    latest = null,
                    NOW,
                    isSelected,
                    InboxSwipes(),
                    onOpen = {},
                    onPerform = {},
                )
            }
        }

    private companion object {
        const val TITLE = "余白をそろえる"
        val NOW = Instant.parse("2026-12-26T03:00:00Z")
    }
}
