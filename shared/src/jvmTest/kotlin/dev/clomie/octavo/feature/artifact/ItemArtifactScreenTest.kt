package dev.clomie.octavo.feature.artifact

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.artifact.ItemArtifact
import dev.clomie.octavo.core.artifact.LoadedArtifact
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.ItemArtifactRef
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.markdownActions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

@OptIn(ExperimentalTestApi::class)
class ItemArtifactScreenTest {
    /** GitHub は、artifact の見出しに名前を付けない。同じ題名の見出しがあっても、選んだ方へ移る */
    @Test
    fun movesToUnnamedHeading() =
        runComposeUiTest {
            val filler = "<p>説明の文。</p>".repeat(60)
            val ref = ItemArtifactRef(IssueRef("toga4", "octavo", 77), 1)
            val artifact =
                ItemArtifact(ref, "設計", ItemArtifact.Kind.Document, Actor.Ghost, Instant.parse("2026-12-25T00:00:00Z"))
            val blocks = readMarkdown("<h2>詳細</h2><p>前の文</p>$filler<h2>詳細</h2><p>後の文</p>$filler")
            setContent {
                OctavoTheme {
                    ItemArtifactScreen(
                        ItemArtifactUiState(ref, LoadedArtifact(artifact, LoadedArtifact.Content.Document(blocks))),
                        onRefresh = {},
                        onBack = {},
                        onOpenInBrowser = {},
                        onShare = {},
                        markdownActions(),
                        pageRenderer = null,
                    )
                }
            }

            onNodeWithContentDescription("Outline").performClick()
            waitForIdle()
            onAllNodes(hasText("詳細") and hasAnyAncestor(isPopup()))[1].performClick()
            waitForIdle()

            onNodeWithText("後の文").assertIsDisplayed()
            onNodeWithText("前の文").assertIsNotDisplayed()
        }

    /** PR ではなく、見ている artifact の場所を送る */
    @Test
    fun sharesArtifactOfPull() =
        runComposeUiTest {
            val ref = ItemArtifactRef(PullRequestRef("toga4", "octavo", 42), 1)
            val artifact =
                ItemArtifact(ref, "報告", ItemArtifact.Kind.Page, Actor.Ghost, Instant.parse("2026-12-25T00:00:00Z"))
            val urls = mutableListOf<String>()
            setContent {
                OctavoTheme {
                    ItemArtifactScreen(
                        ItemArtifactUiState(ref, LoadedArtifact(artifact, LoadedArtifact.Content.Page("<p>1</p>"))),
                        onRefresh = {},
                        onBack = {},
                        onOpenInBrowser = { urls += it },
                        onShare = { urls += it.url },
                        markdownActions(),
                        pageRenderer = null,
                    )
                }
            }

            onNodeWithContentDescription("Share").performClick()
            // ページを動かせないときは、上のバーに加えて、ページの代わりにも出す
            repeat(2) { onAllNodesWithContentDescription("View in browser")[it].performClick() }

            assertEquals(List(3) { "https://github.com/toga4/octavo/pull/42/artifacts/1" }, urls)
        }
}
