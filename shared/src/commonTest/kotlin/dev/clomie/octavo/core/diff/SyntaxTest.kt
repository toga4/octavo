package dev.clomie.octavo.core.diff

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SyntaxTest {
    @Test
    fun marksKeywordsTypesAndComments() {
        assertEquals(
            listOf("K:internal", "K:fun", "T:Row", "T:Modifier", "C:// 行"),
            marks("a.kt", "internal fun load() = Row(Modifier.fill) // 行"),
        )
        assertEquals(listOf("T:@Composable"), marks("a.kt", "@Composable"))
    }

    @Test
    fun ignoresWordsInStrings() {
        assertEquals(listOf("K:val"), marks("a.kt", """val a = "return // Text \" null" """))
        assertEquals(listOf("C:// don't return"), marks("a.go", "// don't return"))
        assertEquals(listOf("K:return"), marks("a.md.go", "it's return"))
    }

    @Test
    fun followsBlocksAcrossLines() {
        assertEquals(
            listOf("K:var", "C:/* a", "C: * return", "C: */", "K:return"),
            marks("a.go", "var x /* a", " * return", " */ return"),
        )
        assertEquals(listOf("K:const", "K:return"), marks("a.ts", "const a = `return", "return` + b", "return"))
    }

    @Test
    fun readsHashAsCommentOnlyAfterSpace() {
        assertEquals(listOf("C:# b"), marks("a.yaml", "url: https://example.com/#top # b"))
    }

    @Test
    fun ignoresCaseOfSql() {
        assertEquals(listOf("K:SELECT", "K:from", "C:-- x"), marks("a.sql", "SELECT Name from Users -- x"))
    }

    @Test
    fun choosesLanguageByFileName() {
        assertNotNull(Syntax.of("docker/Dockerfile"))
        assertNotNull(Syntax.of("A.KT"))
        assertNull(Syntax.of("a.unknown"))
        assertNull(Syntax.of("LICENSE"))
    }

    private fun marks(
        path: String,
        vararg lines: String,
    ): List<String> =
        checkNotNull(Syntax.of(path)).highlight(lines.toList()).flatMapIndexed { index, spans ->
            spans.map { "${it.kind.name.first()}:${lines[index].substring(it.start, it.end)}" }
        }
}
