package dev.clomie.octavo.feature.diff

import androidx.compose.runtime.remember
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.talk.TalkSamples
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.feature.diff.CommitSamples.inPull
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class CommitScreens {
    private val state = CommitSamples.state()

    @Test
    fun commit() = render("commit", state)

    @Test
    fun light() = render("commit-light", state, darkTheme = false)

    /** PR の中で開いたときは、その PR の行を省き、題名を、見るコミットを選ぶ行に見せる。先端のコミットには、コメントを書ける */
    @Test
    fun inPull() =
        renderInPull(
            "commit-in-pull",
            state.inPull().copy(
                commit = CommitSamples.detail.copy(checks = CheckSummary(emptyList(), 0, 9)),
                isAtHead = true,
                isMine = true,
            ),
            CommitSamples.picker(0),
        )

    /** 題名が長いときは、見るコミットを選ぶ行を 2 行にする。作者の名前が長くても、日付と変えた行数は省かない */
    @Test
    fun longTitleInPull() {
        val commit = CommitSamples.commits[3]
        renderInPull(
            "commit-in-pull-long",
            state.inPull().copy(
                commit = CommitSamples.detail.copy(author = commit.author, committedAt = commit.committedAt),
            ),
            CommitSamples.picker(3),
            darkTheme = false,
        )
    }

    /** 続いた 2 つのコミットの変更 */
    @Test
    fun range() = renderInPull("commit-range", CommitSamples.range(), CommitSamples.picker(1, 2))

    /** 前回のレビューの後の変更を見ている。PR の先端までの変更なので、会話を見せ、コメントを書ける */
    @Test
    fun sinceReview() =
        renderInPull(
            "commit-since-review",
            CommitSamples.range().copy(isAtHead = true, isMine = false, notes = DiffSamples.notes),
            CommitSamples.sinceReview,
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

    @Test
    fun finding() = render("commit-find", state.finding("line"))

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

    /** 2 つのブランチの間の変更。PR を作れる */
    @Test
    fun branches() {
        val state = CommitSamples.comparison()
        val subject = DiffSubject.Comparison(DiffSamples.ref.repository, "main", "feature/line-display")
        val detail = state.comparison?.copy(canCreatePull = true)
        render("comparison-branches", state.copy(subject = subject, comparison = detail))
    }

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

    /** 履歴から開いて、まだ読み終えていない */
    @Test
    fun opening() =
        render(
            "commit-opening",
            DiffUiState(state.subject, title = state.title, progress = Progress(isLoading = true)),
        )

    private fun render(
        name: String,
        state: DiffUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        CommitScreen(
            state,
            onPerform = {},
            onOpen = {},
            onOpenInBrowser = {},
            onCopy = {},
            onOpenFiles = {},
            markdownActions = remember { markdownActions() },
            now = TalkSamples.now,
            frame = { _, find, content ->
                CommitFrame(
                    state,
                    find,
                    onBack = {},
                    onOpen = {},
                    onShare = {},
                    onCopy = {},
                    onCreatePull = {},
                    content,
                )
            },
        )
    }

    /** PR の中で、見るコミットを選んだ */
    private fun renderInPull(
        name: String,
        state: DiffUiState,
        picker: CommitPicker,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        DiffStage(
            state,
            DiffSamples.talks(TalkSamples.inDiff),
            onPerform = {},
            now = TalkSamples.now,
            picker = picker,
        )
    }
}
