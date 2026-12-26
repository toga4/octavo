package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.diff.FileKind
import kotlin.test.Test
import kotlin.test.assertEquals

class FileTreeTest {
    @Test
    fun nestsDirectoriesBeforeFiles() {
        assertEquals(
            """
            app/
              diff/
                Line.kt
                List.kt
              App.kt
            README.md
            """.trimIndent(),
            treeOf("README.md", "app/App.kt", "app/diff/Line.kt", "app/diff/List.kt"),
        )
    }

    @Test
    fun joinsDirectoriesWithoutBranches() {
        assertEquals(
            """
            app/src/main/
              kotlin/dev/
                Main.kt
              res/values/
                strings.xml
            gradle/
              libs.versions.toml
            """.trimIndent(),
            treeOf(
                "app/src/main/kotlin/dev/Main.kt",
                "app/src/main/res/values/strings.xml",
                "gradle/libs.versions.toml",
            ),
        )
    }

    /** 名前の先頭が同じだけのディレクトリを、同じものとして扱わない */
    @Test
    fun separatesDirectoriesWithCommonPrefix() {
        assertEquals(
            """
            src/
              diff/
                Line.kt
              diffstat/
                Count.kt
            """.trimIndent(),
            treeOf("src/diff/Line.kt", "src/diffstat/Count.kt"),
        )
    }

    /** 閉じていても、中のファイルの数や変更の行数を見せる */
    @Test
    fun hidesRowsInClosedDirectory() {
        val rows = filesOf("app/App.kt", "app/diff/Line.kt", "app/diff/view/List.kt").toTreeRows(setOf("app/diff/"))

        assertEquals("app/\n  diff/\n  App.kt", rows.toText())
        val closed = rows.filterIsInstance<FileTreeRow.Directory>().last()
        assertEquals(listOf("Line.kt", "List.kt"), closed.files.map { it.file.name })
    }

    /** リストは、差分と同じく種類ごとに分けた順にし、どのディレクトリかを見せる */
    @Test
    fun listsFilesInOrderOfDiff() {
        val rows = filesOf("app/AppTest.kt", "app/diff/Line.kt", "app/App.kt", "README.md").toListRows()

        assertEquals("Line.kt\nApp.kt\nREADME.md\nAppTest.kt", rows.toText())
        assertEquals(listOf("app/diff", "app", "", "app"), rows.map { (it as FileTreeRow.File).directory })
    }

    /** 初めの方はどのファイルも同じことが多いため、見分けやすい終わりの方を残す */
    @Test
    fun keepsTailOfLongPath() {
        fun tail(length: Int) = "app/src/ui/diff".pathTail { it.length <= length }

        assertEquals("app/src/ui/diff", tail(15))
        assertEquals("…/src/ui/diff", tail(14))
        assertEquals("…/ui/diff", tail(12))
        assertEquals("…/diff", tail(0))
        assertEquals("app", "app".pathTail { false })
    }

    @Test
    fun findsCommonDirectory() {
        assertEquals("src/diff/", commonDirectory("src/diff/Line.kt", "src/diff/List.kt"))
        assertEquals("src/", commonDirectory("src/diff/Line.kt", "src/diffstat/Line.kt"))
        assertEquals("", commonDirectory("Line.kt", "List.kt"))
    }

    private fun treeOf(vararg paths: String) = filesOf(*paths).toTreeRows(closed = emptySet()).toText()

    private fun filesOf(vararg paths: String) =
        paths.map { path ->
            val file =
                DiffFile(
                    path = path,
                    previousPath = null,
                    kind = FileKind.of(path, isGenerated = false),
                    additions = 0,
                    deletions = 0,
                    change = DiffFile.Change.Modified,
                    hunks = emptyList(),
                )
            DiffFileState(file, DiffRows(file).build())
        }

    private fun List<FileTreeRow>.toText() =
        joinToString("\n") { row ->
            val label =
                when (row) {
                    is FileTreeRow.Directory -> "${row.label}/"
                    is FileTreeRow.File -> row.state.file.name
                }
            "  ".repeat(row.depth) + label
        }
}
