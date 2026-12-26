package dev.clomie.octavo.feature.diff

import androidx.compose.runtime.remember
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.feature.diff.CommitSamples.inPull
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class CommitScreens {
    private val state = CommitSamples.state()

    @Test
    fun commit() = render("commit", state)

    @Test
    fun light() = render("commit-light", state, darkTheme = false)

    /** PR のコミットの一覧から開いたときは、その PR の行を省く */
    @Test
    fun inPull() =
        render(
            "commit-in-pull",
            state.inPull().copy(commit = CommitSamples.detail.copy(checks = CheckSummary(emptyList(), 0, 9))),
        )

    /** 変えたファイルの無い、マージのコミット */
    @Test
    fun merge() {
        val parent = ParentCommit("0e6b47be20d1c93f5a81", "行の色とタップの処理を切り出す")
        val detail =
            CommitSamples.detail.copy(
                message = emptyList(),
                checks = CheckSummary(emptyList(), running = 2, passed = 5),
                parents = CommitSamples.detail.parents + parent,
            )
        render(
            "commit-merge",
            CommitSamples
                .state(emptyList())
                .copy(title = "Merge pull request #42 from toga4/line-display", commit = detail),
        )
    }

    /** 見出しに見せることを読めなくても、題名と差分は見せる */
    @Test
    fun withoutDetail() = render("commit-without-detail", state.copy(commit = null))

    /** 2 つのタグの間の変更。コミットが多いときは、初めの数件だけを見せる */
    @Test
    fun comparison() = render("comparison", CommitSamples.comparison())

    @Test
    fun comparisonLight() = render("comparison-light", CommitSamples.push(), darkTheme = false)

    /** force push の前と後 */
    @Test
    fun push() = render("comparison-push", CommitSamples.push())

    /** ファイルが多すぎて、GitHub がすべてを返さない */
    @Test
    fun cutComparison() =
        render("comparison-cut", CommitSamples.comparison(listOf(DiffSamples.files[1])).copy(isCut = true))

    /** 名前が長いときは、残りの幅を分け合う。違いが無いこともある */
    @Test
    fun emptyComparison() =
        render(
            "comparison-empty",
            CommitSamples.comparison(emptyList()).copy(
                subject =
                    DiffSubject.Comparison(
                        DiffSamples.ref.repository,
                        before = "release/2026-01-10-line-display",
                        after = "feature/keep-line-numbers-while-scrolling",
                    ),
                comparison = ComparisonDetail(emptyList()),
            ),
        )

    @Test
    fun loading() = render("commit-loading", DiffUiState(state.subject, progress = Progress(isLoading = true)))

    @Test
    fun files() =
        renderScreen("commit-files") {
            DiffFilesPanel(
                state = CommitSamples.state(DiffSamples.tree),
                treeState = rememberFileTreeState(),
                onSelect = {},
                onToggleView = {},
                onShowTree = {},
                onClose = {},
            )
        }

    private fun render(
        name: String,
        state: DiffUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        CommitScreen(
            state,
            onPerform = {},
            onBack = {},
            onOpen = {},
            onOpenInBrowser = {},
            onShare = {},
            onCopy = {},
            markdownActions = remember { MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()) },
            now = TalkSamples.now,
        )
    }
}
