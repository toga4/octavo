package dev.clomie.octavo.feature.file

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.code.SourceLine
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.find.FindAction
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.markdown.readMarkdown
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.markdownActions
import dev.clomie.octavo.waitForOne
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FileScreenTest {
    private val place = CodePlace(RepositoryRef("toga4", "octavo"), "main", "a.kt")
    private val code = SourceCode(SourceLine.readAll("a.kt", List(400) { "line ${it + 1}" }), hasDefinitions = true)
    private var state by mutableStateOf(FileUiState(place).show(OpenedFile(place, "c0ffee", isTag = false, 9, code)))
    private var edit by mutableStateOf(LineEditUiState())
    private val performed = mutableListOf<FileAction>()
    private val edited = mutableListOf<LineEditAction>()
    private val copied = mutableListOf<String>()
    private val shared = mutableListOf<SharedLink>()
    private val commits = mutableListOf<String>()
    private val links = mutableListOf<String>()
    private val uriHandler =
        object : UriHandler {
            override fun openUri(uri: String) {
                links += uri
            }
        }

    /** 行を指す URL から開いたら、その行を選んで見せる */
    @Test
    fun showsTargetLine() =
        runComposeUiTest {
            state = state.copy(selection = LineRange(300, 302), target = 300)
            show()

            waitForOne(hasText("line 300"))
            onNodeWithText("line 300").assertIsDisplayed().assertIsSelected()
            onNodeWithText("line 303").assertIsNotSelected()
            // 前の行も見える
            onNodeWithText("line 295").assertIsDisplayed()
            assertEquals(listOf<FileAction>(FileAction.TargetShown), performed)
        }

    @Test
    fun copiesSelectedLines() =
        runComposeUiTest {
            show()
            onNodeWithText("3 ").performClick()
            assertEquals(listOf<FileAction>(FileAction.SelectLine(3)), performed)

            state = state.copy(selection = LineRange(3, 4))
            onNodeWithContentDescription("Copy permalink").performClick()
            onNodeWithContentDescription("Copy lines").performClick()
            onNodeWithContentDescription("Share").performClick()

            assertEquals(
                listOf("https://github.com/toga4/octavo/blob/c0ffee/a.kt#L3-L4", "line 3\nline 4"),
                copied,
            )
            // ブラウザでは、見ているブランチのまま開く
            assertEquals(listOf("https://github.com/toga4/octavo/blob/main/a.kt#L3-L4"), shared.map { it.url })
        }

    /** 名前を押すと、定義と参照元を探す。名前でない所と、行を選んでいる間は、行を選ぶ */
    @Test
    fun findsNameUnderFinger() =
        runComposeUiTest {
            show()
            // 行の全体ではなく、コードの文字の中の位置を押す
            onNodeWithText("line 3", useUnmergedTree = true).performTouchInput { click(Offset(2f, center.y)) }
            onNodeWithText("line 3", useUnmergedTree = true).performTouchInput { click(Offset(right - 1f, center.y)) }
            state = state.copy(selection = LineRange(3))
            onNodeWithText("line 5", useUnmergedTree = true).performTouchInput { click(Offset(2f, center.y)) }

            assertEquals(
                listOf(FileAction.FindUsages("line", 3), FileAction.SelectLine(3), FileAction.SelectLine(5)),
                performed,
            )
        }

    /** 下から一覧が開いても、押した行が隠れない */
    @Test
    fun keepsTappedLineInView() =
        runComposeUiTest {
            show()
            val last = (1..400).last { onAllNodesWithText("line $it").fetchSemanticsNodes().isNotEmpty() }

            state = state.copy(name = "line", usages = Usages("line", last))

            waitForOne(hasText("Definitions"))
            onNodeWithText("line $last").assertIsDisplayed()
        }

    /** 続いた行の途中まで送っても、その行を変えたコミットが分かり、押すと差分を開ける */
    @Test
    fun keepsBlameHeadingOnTop() =
        runComposeUiTest {
            val ranges =
                listOf(
                    BlameRange(LineRange(1, 200), "C_1", "1111111aaa", age = 10),
                    BlameRange(LineRange(201, 400), "C_2", "2222222bbb", age = 1),
                )
            state = state.copy(view = FileView.Blame, blame = Blame(ranges), target = 100)
            show()

            waitForOne(hasText("line 100"))
            onNodeWithText("1111111").assertIsDisplayed().performClick()
            assertEquals(listOf("1111111aaa"), commits)

            state = state.copy(target = 300)
            waitForOne(hasText("line 300"))
            onNodeWithText("2222222").assertIsDisplayed()
            onNodeWithText("1111111").assertDoesNotExist()
        }

    /** 折り返して画面より高くなった行でも、見つけた所が見える位置まで送る */
    @Test
    fun revealsFoundWordInTallLine() =
        runComposeUiTest {
            state = opened(List(50) { "line" } + (LONG + NEEDLE + LONG) + List(50) { "line" })
            show()

            state = state.finding(NEEDLE)

            waitForOne(isLineOf(NEEDLE))
            waitForIdle()
            val screen = onRoot().fetchSemanticsNode().size
            val word = placeOf(NEEDLE)
            assertTrue(word.top > 100 && word.bottom < screen.height - 60, "$word")
        }

    /** 横に送る表示では、横にも送る。利用者が別の所へ送った後は、引き戻さない */
    @Test
    fun revealsFoundWordSideways() =
        runComposeUiTest {
            state =
                opened(List(200) { "line" } + (LONG + NEEDLE)).copy(
                    display = DisplaySettings(fileDisplay = LineDisplay.Scroll),
                )
            show()

            state = state.finding(NEEDLE)

            waitForOne(isLineOf(NEEDLE))
            waitForIdle()
            val word = placeOf(NEEDLE)
            assertTrue(word.left > 0 && word.right < onRoot().fetchSemanticsNode().size.width, "$word")

            onNode(hasScrollToIndexAction()).performScrollToIndex(0)
            state = state.copy(selection = LineRange(1))
            waitForIdle()
            onNode(isLineOf(NEEDLE)).assertDoesNotExist()
        }

    @Test
    fun searchesFromBar() =
        runComposeUiTest {
            show()
            onNodeWithContentDescription("Next match").assertDoesNotExist()
            onNodeWithContentDescription("Find in file").performClick()
            state = state.finding("line 2")

            onNodeWithContentDescription("Next match").performClick()
            state = state.finding("nowhere")
            onNodeWithText("0/0").assertIsDisplayed()

            assertEquals(
                listOf<FileAction>(
                    FileAction.Find(FindAction.Search("")),
                    FileAction.Find(FindAction.Move(1)),
                ),
                performed.filter { it != FileAction.Find(FindAction.Search("line 2")) },
            )
        }

    /** 整えた文書を見ている間は、その中を探す。コードに替えると検索を閉じる */
    @Test
    fun findsInPreview() =
        runComposeUiTest {
            val document =
                Document(
                    "a.md",
                    url = "https://github.com/toga4/octavo/blob/main/a.md",
                    readMarkdown("<p>前の文</p>".repeat(60) + "<p>終わりの文</p>"),
                )
            state = opened(listOf("# 終わりの文")).copy(view = FileView.Preview, document = document)
            show()
            onNodeWithContentDescription("Find in file").performClick()
            waitForIdle()
            onNode(hasSetTextAction()).performTextInput("終わりの文")
            waitForIdle()
            onNode(isLineOf("終わりの文")).assertIsDisplayed()
            onNodeWithText("1/1").assertIsDisplayed()

            state = state.copy(view = FileView.Source)
            waitForIdle()
            onNodeWithContentDescription("Close search").assertDoesNotExist()
            assertTrue(performed.none { it is FileAction.Find })
        }

    /** 一覧で選んだ見出しは、下にあっても上にあっても、画面の上に見せる。折りたたみの中なら開く */
    @Test
    fun movesByOutline() =
        runComposeUiTest {
            state = preview(GUIDE)
            show()
            for (title in listOf("終わり", "始まり", "隠れた見出し", "途中")) {
                onNodeWithContentDescription("Outline").performClick()
                waitForIdle()
                onNode(hasText(title) and hasAnyAncestor(isPopup())).performScrollTo().performClick()
                waitForIdle()

                assertHeadingAtTop(title)
            }
        }

    /** 文書の中のリンクは、画面を開かずに移る。ほかの文書へのリンクは開く */
    @Test
    fun followsLinksInDocument() =
        runComposeUiTest {
            state =
                preview(
                    """<p><a href="$GUIDE_URL#%E9%80%94%E4%B8%AD">途中へ</a></p><p><a href="$OTHER_URL">外へ</a></p>$GUIDE""",
                )
            show()

            onNodeWithText("外へ").performFirstLinkClick()
            onNodeWithText("途中へ").performFirstLinkClick()
            waitForIdle()

            assertHeadingAtTop("途中")
            assertEquals(listOf(OTHER_URL), links)
        }

    /** URL が指す見出しを、文書を読み終えてから見せる。その後に送った位置は変えない */
    @Test
    fun opensAtHeading() =
        runComposeUiTest {
            state = preview(GUIDE).copy(document = null)
            show(initialHeading = "途中")
            waitForIdle()

            state = preview(GUIDE)
            waitForIdle()
            assertHeadingAtTop("途中")

            onNode(hasScrollToIndexAction()).performTouchInput { swipeDown() }
            waitForIdle()
            val moved = headingTop("途中")
            state = preview(GUIDE)
            waitForIdle()
            assertEquals(moved, headingTop("途中"))
        }

    @Test
    fun hidesOutlineWithoutHeadings() =
        runComposeUiTest {
            state = preview("<p>見出しの無い文書</p>")
            show()

            onNodeWithContentDescription("Outline").assertDoesNotExist()
        }

    private fun preview(html: String) =
        opened(listOf("#")).copy(view = FileView.Preview, document = Document("a.md", GUIDE_URL, readMarkdown(html)))

    /** 上のバーのすぐ下から、画面の上の 4 分の 1 までに見えている */
    private fun ComposeUiTest.assertHeadingAtTop(title: String) {
        onNode(hasText(title) and !hasAnyAncestor(isPopup())).assertIsDisplayed()
        val bar = onNodeWithContentDescription("Outline").fetchSemanticsNode().boundsInRoot.bottom
        val height = onRoot().fetchSemanticsNode().size.height
        assertTrue(headingTop(title) in bar..height / 4f, "$title: ${headingTop(title)}")
    }

    private fun ComposeUiTest.headingTop(title: String): Float =
        onNode(hasText(title) and !hasAnyAncestor(isPopup())).fetchSemanticsNode().boundsInRoot.top

    private fun opened(lines: List<String>) =
        FileUiState(place).show(
            OpenedFile(place, "c0ffee", isTag = false, 9, SourceCode(SourceLine.readAll("a.txt", lines))),
        )

    /** [word] を含む行。同じ言葉の入った検索欄を除く */
    private fun isLineOf(word: String) = hasText(word, substring = true) and hasSetTextAction().not()

    /** 画面の中での、[word] の文字の位置 */
    private fun ComposeUiTest.placeOf(word: String): Rect {
        val node = onNode(isLineOf(word), useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        val _ = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.single()
        val start =
            layout.layoutInput.text.text
                .indexOf(word)
        val first = layout.getBoundingBox(start)
        val last = layout.getBoundingBox(start + word.length - 1)
        return Rect(first.left, first.top, last.right, last.bottom).translate(node.positionInRoot)
    }

    /** 直している間は、別の行を押しても選ばない。欄を広げて戻しても、書いた文を残す */
    @Test
    fun keepsEditedLines() =
        runComposeUiTest {
            state = state.copy(selection = LineRange(2))
            edit = LineEditUiState(EditDraft(place, LineRange(2), before = "line 2"), "c0ffee")
            show()
            waitForOne(hasText("line 5"))

            onNodeWithText("line 5").performClick()
            onNodeWithContentDescription("Code").performTextInput("!")
            onNodeWithContentDescription("Expand editor").performClick()
            waitForOne(hasContentDescription("Collapse editor"))
            onNodeWithText("line 5").assertDoesNotExist()
            onNodeWithContentDescription("Collapse editor").performClick()
            waitForOne(hasText("line 5"))

            onNodeWithText("line 2!").assertExists()
            assertEquals(LineEditAction.Write("line 2!", ""), edited.last())
            assertTrue(performed.none { it is FileAction.SelectLine })
        }

    private fun ComposeUiTest.show(initialHeading: String? = null) =
        setContent {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                OctavoTheme(darkTheme = true) {
                    FileScreen(
                        state,
                        edit,
                        // 見えている行は、送るのが止まってから少し後に届く。ここでは確かめない
                        onPerform = { if (it !is FileAction.ShowLines) performed += it },
                        onEdit = { edited += it },
                        onReload = {},
                        onBack = {},
                        onOpenRepository = {},
                        onOpenHistory = {},
                        onOpenCommit = { commits += it },
                        onOpenInBrowser = {},
                        onShare = { shared += it },
                        onCopy = { copied += it },
                        remember { markdownActions() },
                        initialHeading = initialHeading,
                    )
                }
            }
        }
}

private const val GUIDE_URL = "https://github.com/toga4/octavo/blob/main/a.md"
private const val OTHER_URL = "https://github.com/toga4/octavo/blob/main/b.md#x"
private val FILLER = "<p>説明の文。</p>".repeat(60)

private fun heading(title: String) =
    """<div class="markdown-heading"><h2>$title</h2><a class="anchor" href="#$title"></a></div>"""

private val GUIDE =
    heading("始まり") + FILLER + heading("途中") + FILLER +
        "<details><summary>詳細</summary>$FILLER${heading("隠れた見出し")}$FILLER</details>" +
        heading("終わり") + FILLER

private const val NEEDLE = "needle"

/** 折り返すと、画面より高くなる文 */
private val LONG = "word ".repeat(500)
