package dev.clomie.octavo.feature.checks

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SourceLocationTest {
    @Test
    fun readsEveryWayOfWritingLocation() {
        assertEquals(
            listOf("file:///home/runner/work/o/o/shared/src/AppTest.kt" to 36),
            locations("e: file:///home/runner/work/o/o/shared/src/AppTest.kt:36:13 Unresolved reference 'x'."),
        )
        assertEquals(listOf("src/flask/app.py" to 206), locations("src/flask/app.py:206: error: Incompatible types"))
        assertEquals(listOf("src/a.ts" to 12), locations("src/a.ts(12,5): error TS2322: Type 'string'"))
        assertEquals(listOf("tests/x.py" to 7), locations("""  File "tests/x.py", line 7, in test_it"""))
        assertEquals(listOf("TestBuilders.kt" to 353), locations("at TestBuilders.kt:353"))
        assertEquals(listOf("crates/a/src/b.rs" to 423), locations("--> crates/a/src/b.rs:423:56"))
        assertEquals(listOf("""D:\a\p\p\src\x.py""" to 12), locations("""D:\a\p\p\src\x.py:12: Failed"""))
    }

    @Test
    fun ignoresTextWithoutFileAndLine() {
        assertEquals(emptyList(), locations("Error: connect to 127.0.0.1:8080 failed"))
        assertEquals(emptyList(), locations("4 tests completed, 1 failed"))
        assertEquals(emptyList(), locations("PullsViewModelTest > keepsLists FAILED"))
    }

    @Test
    fun resolvesPathOnlyWhenOneChangedFileMatches() {
        val changed =
            listOf(
                "shared/src/AppTest.kt",
                "androidApp/src/main/AndroidManifest.xml",
                "docs/a/Readme.md",
                "docs/b/Readme.md",
            )

        // ジョブを動かしたマシンの絶対パス
        assertEquals(
            "shared/src/AppTest.kt",
            resolveChangedPath("file:///home/runner/work/octavo/octavo/shared/src/AppTest.kt", changed),
        )
        assertEquals("shared/src/AppTest.kt", resolveChangedPath("""D:\a\o\o\shared\src\AppTest.kt""", changed))
        // サブディレクトリからの相対パス
        assertEquals("shared/src/AppTest.kt", resolveChangedPath("src/AppTest.kt", changed))
        assertEquals("shared/src/AppTest.kt", resolveChangedPath("./AppTest.kt", changed))
        assertEquals("shared/src/AppTest.kt", resolveChangedPath("shared/src/AppTest.kt", changed))
        // 末尾が一致するファイルが 2 つあるときと、1 つも無いとき
        assertNull(resolveChangedPath("Readme.md", changed))
        assertNull(resolveChangedPath("/home/runner/work/o/o/Other.kt", changed))
        // パスの区切りの途中で一致させない
        assertNull(resolveChangedPath("Test.kt", changed))
    }

    @Test
    fun doesNotResolveWhenAbsolutePathMatchesTwoFiles() {
        val changed = listOf("src/a.kt", "a.kt")

        assertNull(resolveChangedPath("/home/runner/work/r/r/src/a.kt", changed))
        assertEquals("src/a.kt", resolveChangedPath("src/a.kt", changed))
    }

    private fun locations(text: String) = locationsIn(text).map { it.path to it.line }
}
