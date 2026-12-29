package dev.clomie.octavo.feature.newpull

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.editor.rememberEditorSize
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class NewPullScreens {
    private val repository = RepositoryRef("toga4", "octavo")
    private val template =
        PullTemplate("pull_request_template.md", "## 概要\n\n## 確認\n\n- [ ] 画像を見た\n- [ ] テストを書いた")
    private val state =
        NewPullUiState(
            PullDraft(repository, "claude/line-number-width"),
            target = PullTarget(repository, "id", "main", listOf(template)),
            template = template,
            comparison = BranchComparison(1, "行番号の幅をそろえる\n\n桁が変わると、コードの始まりがずれるため。"),
        )

    @Test
    fun ready() = render("new-pull", state)

    /** Draft で作る。長い名前のブランチは、どちらも末尾を省く */
    @Test
    fun draft() =
        render(
            "new-pull-draft",
            state.copy(
                draft = state.draft.copy(base = "release/2026-12-more-readable-diffs", title = "行番号の幅をそろえる"),
                isDraft = true,
                comparison = BranchComparison(12),
            ),
            darkTheme = false,
        )

    /** 最近 push したブランチを、初めに並べる */
    @Test
    fun choosingBranch() =
        render(
            "new-pull-branches",
            state.copy(
                headChoices =
                    Choices(
                        listOf("claude/line-number-width", "add-find", "fix-colors", "main")
                            .map { RefChoice(it, isTag = false) },
                        isSearching = false,
                    ),
            ),
        ) { tap("claude/line-number-width") }

    @Test
    fun alreadyOpen() =
        render(
            "new-pull-exists",
            state.copy(comparison = BranchComparison(2, pull = PullRequestRef("toga4", "octavo", 42))),
        )

    @Test
    fun nothingToCompare() = render("new-pull-nothing", state.copy(comparison = BranchComparison(0)))

    /** まだブランチを選んでいない。雛形が 2 つ以上ある */
    @Test
    fun choosingTemplate() =
        render(
            "new-pull-templates",
            state.copy(
                draft = PullDraft(repository),
                target = state.target?.copy(templates = listOf("feature.md", "bug.md").map { PullTemplate(it, "") }),
                template = null,
                comparison = null,
            ),
        )

    @Test
    fun failed() =
        render(
            "new-pull-failed",
            state.copy(
                comparison = null,
                progress = Progress(error = "Could not resolve head ref 'refs/heads/claude/line-number-width'."),
            ),
        )

    private fun render(
        name: String,
        state: NewPullUiState,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        NewPullEditor(
            state,
            rememberEditorSize(isExpanded = true),
            onPerform = {},
            onClose = {},
            onOpenPull = {},
            Modifier.fillMaxSize(),
        )
    }
}
