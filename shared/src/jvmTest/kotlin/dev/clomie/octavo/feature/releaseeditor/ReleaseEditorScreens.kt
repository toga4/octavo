package dev.clomie.octavo.feature.releaseeditor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.editor.rememberEditorSize
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class ReleaseEditorScreens {
    private val text =
        ReleaseText(
            "v0.2.0",
            body = "## What's Changed\n\n* 長い行を折り返す by @hana-k in #41\n* 行番号の幅をそろえる by @toga4 in #42",
        )
    private val state =
        ReleaseEditorUiState(
            RepositoryRef("toga4", "octavo"),
            original = ReleaseText(),
            text = text,
            defaultBranch = "main",
        )

    @Test
    fun ready() = render("release-new", state)

    /** まだタグを選んでいない */
    @Test
    fun blank() = render("release-new-blank", state.copy(text = ReleaseText()), darkTheme = false)

    /** 長い名前のタグとブランチは、末尾を省く */
    @Test
    fun long() =
        render(
            "release-new-long",
            state.copy(
                text =
                    text
                        .copy(tag = "some-package-name@1.12.0-beta.3", target = "release/2026-12-more-readable-diffs"),
                staysDraft = true,
            ),
        )

    /** 書いた名前のタグが無ければ、新しく作れる */
    @Test
    fun choosingTag() =
        render(
            "release-new-tags",
            state.copy(
                tagChoices =
                    Choices(
                        listOf("v0.1.9", "v0.1.8").map { TagChoice(it) } + TagChoice("v0.1", isNew = true),
                        isSearching = false,
                    ),
            ),
        ) { tap("v0.2.0") }

    @Test
    fun publishing() = render("release-new-publishing", state) { tap("Publish release") }

    @Test
    fun editing() =
        render(
            "release-edit",
            state.copy(
                id = 7,
                original = text.copy(body = ""),
                text = text.copy(name = "行を読みやすくする", label = ReleaseLabel.Prerelease),
                isPublished = true,
                hasTag = true,
            ),
        )

    /** 読み終えるまで、開く前の画面で分かっているタグだけを見せる */
    @Test
    fun opening() =
        render(
            "release-edit-opening",
            ReleaseEditorUiState(state.repository, id = 7, text = ReleaseText("v0.2.0")),
        )

    @Test
    fun failed() = render("release-new-failed", state.copy(progress = Progress(error = "tag_name: already_exists")))

    private fun render(
        name: String,
        state: ReleaseEditorUiState,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        ReleaseEditor(
            state,
            rememberEditorSize(isExpanded = true),
            onPerform = {},
            onClose = {},
            Modifier.fillMaxSize(),
        )
    }
}
