package dev.clomie.octavo.feature.code

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class CodeScreens {
    @Test
    fun loaded() = render("code", state)

    @Test
    fun light() = render("code-light", state, darkTheme = false)

    /** 開いたフォルダーと、読んでいるフォルダー */
    @Test
    fun opened() =
        render(
            "code-open",
            state.copy(open = setOf("docs", "design", "shared", "shared/src/commonMain/kotlin/dev/clomie/octavo/core")),
        )

    @Test
    fun choosingRef() =
        render(
            "code-refs",
            state.copy(
                refs =
                    Choices(
                        listOf("feature/file-tree", "main", "wrap-long-lines").map { RefChoice(it, isTag = false) } +
                            listOf("v0.1.202", "v0.1.201").map { RefChoice(it, isTag = true) },
                        isSearching = false,
                    ),
            ),
        ) { press(x = 40f, y = 21f) }

    /** 長い名前でも、右のボタンを押し出さない */
    @Test
    fun longRef() =
        render(
            "code-long-ref",
            state.copy(revision = "feature/show-every-file-of-the-repository-in-a-tree-that-opens-in-place"),
        )

    @Test
    fun searching() =
        render(
            "code-search",
            state.copy(
                search =
                    FileSearch(
                        "diff",
                        listOf(
                            "shared/src/commonMain/kotlin/dev/clomie/octavo/core/diff/Diff.kt",
                            "shared/src/commonMain/kotlin/dev/clomie/octavo/core/diff/DiffLine.kt",
                            "design/Diff.dc.html",
                            "shared/src/commonMain/kotlin/dev/clomie/octavo/core/diff/Syntax.kt",
                        ),
                        isCut = true,
                    ),
            ),
        )

    @Test
    fun failed() =
        render(
            "code-failed",
            CodeUiState(progress = Progress(error = "GitHub に接続できない")),
        )

    @Test
    fun empty() = render("code-empty", CodeUiState(isEmpty = true))

    private fun render(
        name: String,
        state: CodeUiState,
        darkTheme: Boolean = true,
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        CodeScreen(
            state,
            onPerform = {},
            onRefresh = {},
            onOpenFile = {},
            onOpenSubmodule = {},
            onOpenHistory = {},
            MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
        )
    }

    private val state =
        CodeUiState(
            revision = "main",
            commit = "c0ffee",
            folders =
                mapOf(
                    "" to
                        folders("", "androidApp", "config", "design", "docs", "shared") +
                        CodeEntry("theme", CodeEntry.Kind.Submodule) +
                        files("", "README.md", "build.gradle.kts", "gradlew", "icon.svg") +
                        CodeEntry("LICENSE", CodeEntry.Kind.Link),
                    "design" to files("design", "Diff.dc.html", "canvas.json"),
                    "shared" to folders("shared", "src"),
                    "shared/src" to folders("shared/src", "commonMain"),
                    "shared/src/commonMain" to folders("shared/src/commonMain", "kotlin/dev/clomie/octavo"),
                    ROOT to folders(ROOT, "core", "feature") + files(ROOT, "App.kt"),
                    "$ROOT/core" to
                        folders("$ROOT/core", "design", "diff") +
                        files("$ROOT/core", "AVeryLongFileNameThatDoesNotFit.kt"),
                ),
            readme =
                Document(
                    "README.md",
                    readMarkdown(
                        """<h1>Octavo</h1><p>GitHub を手元で読み書きするための、自分用の Android アプリ。</p>
                        <h2>機能</h2><ul><li>PR の差分を読む</li><li><a href="https://example.com">コードを読む</a></li></ul>""",
                    ),
                ),
        )

    private fun folders(
        parent: String,
        vararg names: String,
    ) = names.map { CodeEntry("$parent/$it".removePrefix("/"), CodeEntry.Kind.Folder) }

    private fun files(
        parent: String,
        vararg names: String,
    ) = names.map { CodeEntry("$parent/$it".removePrefix("/"), CodeEntry.Kind.File) }

    private companion object {
        const val ROOT = "shared/src/commonMain/kotlin/dev/clomie/octavo"
    }
}
