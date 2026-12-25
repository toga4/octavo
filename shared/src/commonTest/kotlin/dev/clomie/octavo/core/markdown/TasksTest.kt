package dev.clomie.octavo.core.markdown

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TasksTest {
    @Test
    fun togglesTaskAnywhere() {
        val blocks =
            readMarkdown(
                "<ul>${task("a", inner = "<ul>${task("b")}</ul>")}</ul>" +
                    "<blockquote><ul>${task("c", isDone = true)}</ul></blockquote>" +
                    "<details><summary>x</summary><ul>${task("d")}</ul></details>" +
                    "<table><tr><td><ul>${task("e")}</ul></td></tr></table>",
            )
        assertEquals("a b C d e", blocks.summary())

        assertEquals("a B C d e", blocks.toggleTask(blocks.tasks(), 1).summary())
        assertEquals("a b c d e", blocks.toggleTask(blocks.tasks(), 2).summary())
        assertEquals("a b C D e", blocks.toggleTask(blocks.tasks(), 3).summary())
        assertEquals("a b C d E", blocks.toggleTask(blocks.tasks(), 4).summary())
    }

    @Test
    fun keepsTaskChangedAfterReading() {
        val before = readMarkdown("<ul>${task("a")}${task("b")}</ul>")
        val current = readMarkdown("<ul>${task("a", isDone = true)}${task("c")}</ul>")

        assertEquals("A c", current.toggleTask(before.tasks(), 0).summary())
        assertEquals("A c", current.toggleTask(before.tasks(), 1).summary())
    }

    /** 畳んだ会話の行には、文のある最初のまとまりを、改行せずに見せる */
    @Test
    fun findsFirstLine() {
        val image = "<p><img src=\"https://example.com/a.png\" alt=\"図\"></p>"

        assertEquals("1 行目 2 行目", readMarkdown("$image<p>1 行目<br>2 行目</p><p>次</p>").firstLine())
        assertEquals("見出し", readMarkdown("<h2>見出し</h2><p>本文</p>").firstLine())
        assertEquals("項目", readMarkdown("<ul><li>項目</li><li>次</li></ul>").firstLine())
        assertEquals("", readMarkdown(image).firstLine())
    }

    @Test
    fun rewritesOnlyMark() {
        val markdown = "- [ ] a\r\n- [X] b\r\n  1. [ ] c\r\n> * [ ] d"

        assertEquals("- [x] a\r\n- [X] b\r\n  1. [ ] c\r\n> * [ ] d", toggle(markdown, "a B c d", 0))
        assertEquals("- [ ] a\r\n- [ ] b\r\n  1. [ ] c\r\n> * [ ] d", toggle(markdown, "a B c d", 1))
        assertEquals("- [ ] a\r\n- [X] b\r\n  1. [x] c\r\n> * [ ] d", toggle(markdown, "a B c d", 2))
        assertEquals("- [ ] a\r\n- [X] b\r\n  1. [ ] c\r\n> * [x] d", toggle(markdown, "a B c d", 3))
    }

    @Test
    fun skipsCodeAndComments() {
        val markdown =
            """
            ```
            - [ ] コード
            ~~~
            ```
            - ~~~~ text
              - [ ] コード
              ~~~
              ~~~~
            <!-- 書き方
            - [ ] コメント -->
            <!-- 1 行 -->
            - [ ]
            文の中の - [ ] は、チェックボックスではない
            - [ ] a <!-- 後ろの
            - [ ] コメント
            -->
            - [ ] b
            """.trimIndent()

        assertEquals(markdown.replace("- [ ] b", "- [x] b"), toggle(markdown, "a b", 1))
    }

    /** 位置を読み違えたまま、別の項目を変えない */
    @Test
    fun refusesWhenTasksDiffer() {
        assertNull(toggle("- [ ] a", "a b", 0))
        assertNull(toggle("- [ ] a\n- [x] b", "A b", 0))
        assertNull(toggle("- [ ] a", "a", 1))
    }

    /** 大文字は、済みの項目 */
    private fun toggle(
        markdown: String,
        tasks: String,
        index: Int,
    ) = toggleTaskIn(markdown, tasks.split(' ').map { MarkdownTask(it.first().isUpperCase(), it) }, index)

    private fun List<MarkdownBlock>.summary() =
        tasks().joinToString(" ") { if (it.isDone) it.text.uppercase() else it.text }

    private fun task(
        text: String,
        isDone: Boolean = false,
        inner: String = "",
    ) = """<li class="task-list-item"><input type="checkbox"${if (isDone) " checked" else ""}> $text$inner</li>"""
}
