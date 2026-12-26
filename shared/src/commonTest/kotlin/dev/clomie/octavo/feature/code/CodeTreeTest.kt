package dev.clomie.octavo.feature.code

import kotlin.test.Test
import kotlin.test.assertEquals

class CodeTreeTest {
    private val folders =
        mapOf(
            "" to listOf(folder("app"), folder("docs"), file("README.md")),
            "app" to listOf(folder("app/src")),
            "app/src" to listOf(folder("app/src/main")),
            "app/src/main" to listOf(folder("app/src/main/ui"), file("app/src/main/App.kt")),
        )

    @Test
    fun showsOnlyRootAtFirst() {
        assertEquals(listOf("app", "docs", "README.md"), rows(open = emptySet()))
    }

    /** 中身がフォルダー 1 つだけのフォルダーは、その先と 1 行にまとめる */
    @Test
    fun joinsFoldersWithSingleChild() {
        assertEquals(listOf("app/src/main", "  ui", "  App.kt", "docs", "README.md"), rows(open = setOf("app")))
        assertEquals("app", codeRows(folders, setOf("app")).first().entry.path)
    }

    /** 読み終えるまでは、開いた行だけを見せる */
    @Test
    fun marksFolderBeingRead() {
        val rows = codeRows(folders, setOf("docs"))

        assertEquals(listOf("docs"), rows.filter { it.isReading }.map { it.label })
        assertEquals(listOf("docs"), rows.filter { it.isOpen }.map { it.label })
    }

    @Test
    fun findsFoldersAbove() {
        assertEquals(setOf("a", "a/b"), foldersAbove("a/b/c.kt"))
        assertEquals(emptySet(), foldersAbove("c.kt"))
    }

    /** 名前に合うものを、パスだけに合うものより先に並べる */
    @Test
    fun findsPaths() {
        val paths = listOf("diff/core/Lines.kt", "core/diff/DiffRow.kt", "core/Diff.kt", "docs/a.md")

        assertEquals(listOf("core/Diff.kt", "core/diff/DiffRow.kt", "diff/core/Lines.kt"), paths.findPaths("DIFF"))
        assertEquals(listOf("core/diff/DiffRow.kt"), paths.findPaths("core  row"))
        assertEquals(emptyList(), paths.findPaths(" "))
    }

    private fun rows(open: Set<String>) = codeRows(folders, open).map { "  ".repeat(it.depth) + it.label }

    private fun folder(path: String) = CodeEntry(path, CodeEntry.Kind.Folder)

    private fun file(path: String) = CodeEntry(path, CodeEntry.Kind.File)
}
