package dev.clomie.octavo.feature.file

import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.installImages
import dev.clomie.octavo.renderScreen
import kotlin.test.Test

class FileScreens {
    @Test
    fun code() = render("file", shown("shared/src/commonMain/kotlin/dev/clomie/octavo/core/diff/LineWrap.kt", CODE))

    @Test
    fun light() =
        render(
            "file-light",
            shown("LineWrap.kt", CODE).copy(selection = LineRange(4, 6)),
            darkTheme = false,
        )

    @Test
    fun selected() =
        render(
            "file-selected",
            shown("shared/src/LineWrap.kt", CODE).copy(
                selection = LineRange(4, 6),
                display = DisplaySettings(fileDisplay = LineDisplay.Scroll),
            ),
        )

    @Test
    fun document() =
        render(
            "file-document",
            shown("docs/guide.md", "# 使い方").copy(
                view = FileView.Preview,
                document =
                    Document(
                        "docs/guide.md",
                        readMarkdown("<h1>使い方</h1><p>リポジトリを開き、<strong>コード</strong>のタブを押す。</p>"),
                    ),
            ),
        )

    @Test
    fun image() {
        installImages(width = 640, height = 400) { it.endsWith("icon.png") }
        render(
            "file-image",
            FileUiState(place("design/icon.png"))
                .show(OpenedFile(place("design/icon.png"), SHA, isTag = false, 9_000, null)),
        )
    }

    @Test
    fun binary() =
        render(
            "file-binary",
            FileUiState(place("app.jks")).show(OpenedFile(place("app.jks"), SHA, isTag = false, 2_700_000, null)),
        )

    @Test
    fun loading() =
        render(
            "file-loading",
            FileUiState(place("README.md").copy(revision = SHA), progress = Progress(isLoading = true)),
        )

    private fun shown(
        path: String,
        text: String,
    ): FileUiState {
        val code = SourceCode(SourceLine.readAll(path, text.lines()))
        return FileUiState(place(path))
            .show(OpenedFile(place(path), SHA, isTag = false, text.length.toLong(), code))
            .copy(
                view = FileView.Source,
            )
    }

    private fun place(path: String) = CodePlace(RepositoryRef("toga4", "octavo"), "main", path)

    private fun render(
        name: String,
        state: FileUiState,
        darkTheme: Boolean = true,
    ) = renderScreen(name, darkTheme) {
        FileScreen(
            state,
            onPerform = {},
            onReload = {},
            onBack = {},
            onOpenRepository = {},
            onOpenHistory = {},
            onOpenInBrowser = {},
            onCopy = {},
            MarkdownActions(onCopy = {}, onReload = {}, MarkdownRenderers()),
        )
    }

    private companion object {
        const val SHA = "0123456789abcdef0123456789abcdef01234567"
        val CODE =
            """
            package dev.clomie.octavo.core.diff

            /** 半角の幅を 1、全角の幅を 2 とした、文字列の幅 */
            internal fun String.columns(): Int {
                var columns = 0
                for (char in this) columns += if (char.isWide) 2 else 1
                return columns
            }

            /** 幅 [columns] に収まるように、単語の区切りで折り返す。字下げは、折り返した行にも付ける */
            internal fun wrapLine(text: String, columns: Int): WrappedText {
                val indent = text.takeWhile { it == ' ' }.length.coerceAtMost(columns / 2)
                if (text.columns() <= columns) return WrappedText(text, emptyList(), indent)
                TODO("続きを書く")
            }
            """.trimIndent()
    }
}
