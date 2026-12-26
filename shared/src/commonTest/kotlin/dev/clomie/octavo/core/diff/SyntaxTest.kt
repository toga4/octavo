package dev.clomie.octavo.core.diff

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SyntaxTest {
    @Test
    fun marksKeywordsTypesAndComments() {
        assertEquals(
            listOf("K:internal", "K:fun", "F:load", "T:Row", "T:Modifier", "C:// 行"),
            marks("a.kt", "internal fun load() = Row(Modifier.fill) // 行"),
        )
        assertEquals(listOf("T:@Composable"), marks("a.kt", "@Composable"))
    }

    @Test
    fun ignoresWordsInStrings() {
        val quoted = """"return // Text \" null""""
        assertEquals(listOf("K:val", "S:$quoted"), marks("a.kt", "val a = $quoted "))
        assertEquals(listOf("C:// don't return"), marks("a.go", "// don't return"))
    }

    /** 英文のアポストロフィを、文字列の始まりとして読まない */
    @Test
    fun readsApostropheAsPartOfWord() {
        assertEquals(listOf("K:return"), marks("a.go", "it's return isn't"))
        assertEquals(listOf("K:return", "S:'a'"), marks("a.py", "return f'a'"))
    }

    @Test
    fun marksNumbers() {
        assertEquals(listOf("N:0xFF", "N:1.5f", "N:1", "N:9"), marks("a.kt", "a1 + 0xFF + 1.5f + 1..9"))
        assertEquals(listOf("N:12", "K:true"), marks("a.yaml", "size: 12 # on".substringBefore(" #") + " true"))
    }

    /** 文章の括弧と数を、コードとして読まない */
    @Test
    fun marksOnlyCommentsInMarkdown() {
        assertEquals(listOf("C:<!-- a -->"), marks("a.md", """名前(例) は "b" の 12 個 <!-- a -->"""))
        assertEquals(listOf("""S:"x""""), marks("a.html", """<a href="x">y (12)</a>"""))
    }

    @Test
    fun marksCallsOfKeywordlessNames() {
        assertEquals(listOf("K:if", "F:load"), marks("a.go", "if (a) load(b)"))
        assertEquals(listOf("F:build"), marks("a.sh", "build() {"))
    }

    @Test
    fun followsBlocksAcrossLines() {
        assertEquals(
            listOf("K:var", "C:/* a", "C: * return", "C: */", "K:return"),
            marks("a.go", "var x /* a", " * return", " */ return"),
        )
        assertEquals(
            listOf("K:const", "S:`return", "S:return`", "K:return"),
            marks("a.ts", "const a = `return", "return` + b", "return"),
        )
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

    /** 検索で、同じ言語のファイルに絞るために使う */
    @Test
    fun knowsExtensions() {
        assertEquals(listOf("kt", "kts", "gradle"), Syntax.of("a.kts")?.extensions)
        assertEquals(listOf("go"), Syntax.of("go.mod")?.extensions)
    }

    private fun marks(
        path: String,
        vararg lines: String,
    ): List<String> =
        checkNotNull(Syntax.of(path)).highlight(lines.toList()).flatMapIndexed { index, spans ->
            spans.map { "${it.kind.name.first()}:${lines[index].substring(it.start, it.end)}" }
        }
}
