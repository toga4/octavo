package dev.clomie.octavo.feature.file

import dev.clomie.octavo.Stage
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.find.Finding
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.installImages
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.renderScreen
import kotlin.test.Test
import kotlin.time.Instant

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

    /** 書き込めるリポジトリのブランチでは、選んだ行を直せる */
    @Test
    fun editable() = render("file-selected-editable", editable)

    /** 選んだ行を直し、見ているブランチか、新しいブランチにコミットする */
    @Test
    fun editing() = render("file-edit", editable, edit = editing)

    @Test
    fun editingLight() =
        render(
            "file-edit-light",
            editable,
            darkTheme = false,
            edit =
                editing.copy(
                    draft =
                        editing.draft?.copy(
                            place =
                                place("shared/src/LineWrap.kt")
                                    .copy(revision = "claude/line-number-width-of-long-files"),
                            message = "折り返しの幅を直す",
                        ),
                    isNewBranch = false,
                    progress = Progress(error = "This file has changed on main since you opened it"),
                ),
        )

    /** 欄を広げると、ファイルを隠す */
    @Test
    fun editingExpanded() = render("file-edit-expanded", editable, edit = editing) { tap("Expand editor") }

    /** 名前を押して、定義と参照元を探した */
    @Test
    fun usages() = render("file-usages", withUsages)

    @Test
    fun usagesLight() =
        render(
            "file-usages-light",
            withUsages.copy(usages = withUsages.usages?.copy(found = emptyList(), isSearching = true)),
            darkTheme = false,
        )

    /** 上のバーのボタンが、いちばん多くなる */
    @Test
    fun documentSource() =
        render(
            "file-document-source",
            shown("docs/guide.md", "# 使い方\n\nリポジトリを開き、**コード**のタブを押す。"),
        )

    @Test
    fun finding() = render("file-find", found)

    @Test
    fun findingLight() = render("file-find-light", found, darkTheme = false)

    @Test
    fun blame() = render("file-blame", blamed)

    /** 見出しの途中まで送り、見ている行のコミットを上の端に残す */
    @Test
    fun blameLight() = render("file-blame-light", longBlamed, darkTheme = false)

    @Test
    fun document() =
        render(
            "file-document",
            shown("docs/guide.md", "# 使い方").copy(
                view = FileView.Preview,
                document =
                    Document(
                        "docs/guide.md",
                        url = "https://github.com/toga4/octavo/blob/main/docs/guide.md",
                        readMarkdown("<h1>使い方</h1><p>リポジトリを開き、<strong>コード</strong>のタブを押す。</p>"),
                    ),
            ),
        )

    /** 見出しの一覧。深さを字下げで示す */
    @Test
    fun outline() {
        fun heading(
            level: Int,
            title: String,
        ) =
            """<div class="markdown-heading"><h$level>$title</h$level><a class="anchor" href="#$title"></a></div><p>説明</p>"""
        val body =
            heading(1, "使い方") + heading(2, "リポジトリを開く") + heading(3, "コードを読む") +
                heading(3, "とても長い見出しは、メニューの幅に収まらないため、終わりを省いて見せる") + heading(2, "設定")
        render(
            "file-document-outline",
            shown("docs/guide.md", "# 使い方").copy(
                view = FileView.Preview,
                document =
                    Document(
                        "docs/guide.md",
                        url = "https://github.com/toga4/octavo/blob/main/docs/guide.md",
                        readMarkdown(body),
                    ),
            ),
        ) { tap("Outline") }
    }

    /** 整えた文書の中も、コードと同じように探す */
    @Test
    fun findingInDocument() {
        val document =
            "<h1>使い方</h1><p>リポジトリを開き、<strong>コード</strong>のタブを押す。</p>" +
                "<table><tr><th>コード</th><th>意味</th></tr><tr><td><code>main</code></td><td>既定のブランチ</td></tr></table>" +
                "<pre><code>fun main() = println(\"コードの例\")</code></pre>"
        render(
            "file-document-find",
            shown("docs/guide.md", "# 使い方").copy(
                view = FileView.Preview,
                document =
                    Document(
                        "docs/guide.md",
                        url = "https://github.com/toga4/octavo/blob/main/docs/guide.md",
                        readMarkdown(document),
                    ),
            ),
        ) {
            tap("Find in file")
            type("コード")
        }
    }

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
        edit: LineEditUiState = LineEditUiState(),
        interact: Stage.() -> Unit = {},
    ) = renderScreen(name, darkTheme, interact) {
        FileScreen(
            state,
            edit,
            onPerform = {},
            onEdit = {},
            onReload = {},
            onBack = {},
            onOpenRepository = {},
            onOpenHistory = {},
            onOpenCommit = {},
            onOpenInBrowser = {},
            onShare = {},
            onCopy = {},
            markdownActions(),
            now = Instant.parse("2026-12-26T09:00:00Z"),
        )
    }

    private val editable: FileUiState
        get() {
            val state = shown("shared/src/LineWrap.kt", CODE)
            val file = checkNotNull(state.file)
            return state.copy(
                file = OpenedFile(file.place, file.commit, file.isTag, file.bytes, file.code, canCommit = true),
                selection = LineRange(4, 6),
            )
        }

    private val editing: LineEditUiState
        get() =
            LineEditUiState(
                EditDraft(
                    place("shared/src/LineWrap.kt"),
                    LineRange(4, 6),
                    before = "",
                    text = CODE.lines().subList(3, 6).joinToString("\n"),
                ),
                SHA,
                isNewBranch = true,
            )

    private val found: FileUiState
        get() = shown("shared/src/commonMain/kotlin/dev/clomie/octavo/core/diff/LineWrap.kt", CODE).finding("columns")

    private val withUsages: FileUiState
        get() {
            val path = "shared/src/LineWrap.kt"
            val state = shown(path, CODE)
            val others =
                listOf(
                    "shared/src/SourceLine.kt" to "        maxOf { it.shownText().columns() }",
                    "shared/src/SourceLineTest.kt" to "        assertEquals(4, \"全角\".columns())",
                )
            val found =
                findUsages(path, checkNotNull(state.file?.code).lines, "columns") +
                    others.flatMap { (path, line) ->
                        findUsages(path, SourceLine.readAll(path, List(41) { "" } + line), "columns")
                    }
            return state.copy(name = "columns", usages = Usages("columns", number = 13, found))
        }

    private val blamed: FileUiState
        get() {
            val ranges =
                listOf(
                    BlameRange(LineRange(1, 3), "C_1", "1a2b3c4d5e", age = 10),
                    BlameRange(LineRange(4, 4), "C_2", "2b3c4d5e6f", age = 6),
                    BlameRange(LineRange(5, 8), "C_1", "1a2b3c4d5e", age = 10),
                    BlameRange(LineRange(9, 10), "C_3", "3c4d5e6f70", age = 1),
                    BlameRange(LineRange(11, 15), "C_4", "4d5e6f7081", age = 3),
                )
            return shown("shared/src/LineWrap.kt", CODE).copy(
                view = FileView.Blame,
                blame = Blame(ranges),
                commits =
                    mapOf(
                        "C_1" to commit("文字の幅を数える", "hana-k", "2026-06-01T09:00:00Z", parent = null),
                        "C_2" to commit("全角の幅を 2 として数えるように、説明と名前をそろえて直す", "toga4", "2026-10-03T09:00:00Z"),
                        "C_3" to commit("折り返した行にも字下げを付ける", "toga4", "2026-12-26T06:00:00Z"),
                    ),
            )
        }

    /** 画面に収まらない長さのファイルの、3 つ目の範囲の途中 */
    private val longBlamed: FileUiState
        get() {
            val ranges =
                listOf(
                    BlameRange(LineRange(1, 20), "C_1", "1a2b3c4d5e", age = 10),
                    BlameRange(LineRange(21, 45), "C_2", "2b3c4d5e6f", age = 6),
                    BlameRange(LineRange(46, 110), "C_3", "3c4d5e6f70", age = 1),
                )
            val code = List(8) { CODE }.joinToString("\n")
            return shown("shared/src/LineWrap.kt", code).copy(
                view = FileView.Blame,
                target = 70,
                blame = Blame(ranges),
                commits = blamed.commits,
            )
        }

    private fun commit(
        title: String,
        author: String,
        at: String,
        parent: String? = "0a1b2c3d4e",
    ) = BlamedCommit("", title, Actor(author, null, isPerson = true), Instant.parse(at), parent, isInParent = true)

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

/** [word] を探し、最初に見つけた所を見せる */
internal fun FileUiState.finding(word: String): FileUiState {
    val hits = file?.code?.search(word).orEmpty()
    return copy(found = Finding(word, hits, isDone = true, serial = found.serial).move(1))
}
