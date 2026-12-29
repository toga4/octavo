package dev.clomie.octavo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.repository.Popularity
import dev.clomie.octavo.feature.overview.About
import dev.clomie.octavo.feature.overview.Attention
import dev.clomie.octavo.feature.overview.LatestCommit
import dev.clomie.octavo.feature.overview.Overview
import dev.clomie.octavo.feature.overview.OverviewScreen
import dev.clomie.octavo.feature.overview.OverviewUiState
import dev.clomie.octavo.feature.repository.RepositoryHead
import dev.clomie.octavo.feature.repository.RepositoryScreen
import dev.clomie.octavo.feature.repository.RepositoryTab
import dev.clomie.octavo.feature.repository.RepositoryUiState
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Instant

/** リポジトリの画面から、README の中を探す */
@OptIn(ExperimentalTestApi::class)
class RepositoryFindTest {
    @Test
    fun screen() =
        renderScreen(
            "overview-repository-find",
            interact = {
                tap("Find in README")
                type("検索")
                tap("Next match")
            },
        ) { Repository() }

    /** 見えていない README の中も探す。別のタブへ移ると、検索を閉じる */
    @Test
    fun findsInReadme() =
        runComposeUiTest {
            setContent { OctavoTheme { Repository() } }
            onNodeWithContentDescription("Find in README").performClick()
            waitForIdle()
            onNodeWithContentDescription("Share").assertDoesNotExist()
            onNode(hasSetTextAction()).performTextInput("最後の文")
            waitForIdle()
            onNodeWithText("最後の文。").assertIsDisplayed()
            onNodeWithText("1/1").assertIsDisplayed()

            onAllNodes(hasText("Code")).onFirst().performClick()
            waitForIdle()
            onNodeWithContentDescription("Share").assertIsDisplayed()

            onAllNodes(hasText("Overview")).onFirst().performClick()
            waitForIdle()
            onNodeWithContentDescription("Share").assertIsDisplayed()
        }

    /** README の見出しを指す URL から開くと、画面に無い README でも、その見出しを見せる */
    @Test
    fun opensAtHeadingOfReadme() =
        runComposeUiTest {
            setContent { OctavoTheme { Repository(initialHeading = "終わり") } }
            waitForIdle()

            onNodeWithText("終わりに").assertIsDisplayed()
            onNodeWithText("最後の文。").assertIsDisplayed()
        }

    /** リポジトリの URL で README の見出しを指すリンクは、画面を重ねずに移る。上に残る README の行には隠れない */
    @Test
    fun followsLinkToHeadingOfReadme() =
        runComposeUiTest {
            setContent { OctavoTheme { Repository(initialHeading = "終わり") } }
            waitForIdle()

            onNodeWithText("検索へ戻る").performFirstLinkClick()
            waitForIdle()

            val bar = onNodeWithText("README.md").fetchSemanticsNode().boundsInRoot
            val heading = onNodeWithText("検索").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(heading.top in bar.bottom..bar.bottom + bar.height * 2, "$bar $heading")
        }

    @Composable
    private fun Repository(initialHeading: String? = null) {
        val actions =
            remember {
                markdownActions()
            }
        RepositoryScreen(
            state,
            onRetry = {},
            onTogglePin = {},
            onBack = {},
            onSearch = {},
            onShare = {},
            onOpenInBrowser = {},
        ) { tab, _, holdFind ->
            if (tab != RepositoryTab.Overview) return@RepositoryScreen
            OverviewScreen(
                overview,
                onRefresh = {},
                onStar = {},
                onOpenFile = { _, _ -> },
                onOpenHistory = {},
                onOpenBranches = {},
                onOpenRelease = {},
                holdFind,
                actions,
                initialHeading = initialHeading,
                now = Instant.parse("2026-12-26T09:00:00Z"),
            )
        }
    }

    private val ref = RepositoryRef("toga4", "octavo")
    private val owner = Actor("toga4", avatarUrl = null, isPerson = true)
    private val state = RepositoryUiState(ref, RepositoryHead(ref, owner, canWrite = true, issues = 4, pulls = 2))
    private val overview =
        OverviewUiState(
            Overview(
                "R_1",
                About(readMarkdown("<div>GitHub を手元で読み書きするための、自分用の Android アプリ</div>")),
                Attention(Popularity(stars = 128, forks = 14), watchers = 6),
                latest =
                    LatestCommit(
                        "C_1",
                        CodePlace(ref, "main"),
                        "c0ffee",
                        "README の中を探せるようにする",
                        owner,
                        Instant.parse("2026-12-26T06:00:00Z"),
                    ),
            ),
            readme =
                Document(
                    "README.md",
                    url = "https://github.com/toga4/octavo/blob/main/README.md",
                    readMarkdown(
                        "<h1>Octavo</h1><p>GitHub を手元で読み書きするための、自分用の Android アプリ。</p>" +
                            """<div class="markdown-heading"><h2>検索</h2><a class="anchor" href="#検索"></a></div>""" +
                            "<p>差分とファイルの中を、<code>core/find</code> の検索で探す。</p>" +
                            "<p>機能ごとの説明を続ける。</p>".repeat(30) +
                            """<div class="markdown-heading"><h2>終わりに</h2><a class="anchor" href="#終わり"></a></div>""" +
                            """<p><a href="https://github.com/toga4/octavo?tab=readme-ov-file#検索">検索へ戻る</a></p>""" +
                            "<p>最後の文。</p>",
                    ),
                ),
        )
}
