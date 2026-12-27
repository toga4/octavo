package dev.clomie.octavo.feature.search

import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.ItemKind
import kotlin.test.Test
import kotlin.test.assertEquals

class SearchRequestTest {
    private val octavo = RepositoryRef("toga4", "octavo")

    @Test
    fun asksInScope() {
        assertEquals("repo:toga4/octavo is:pr (a OR b)", SearchRequest("a OR b", octavo).toQuery(ItemKind.Pull))
        assertEquals("is:issue (a)", SearchRequest("a").toQuery(ItemKind.Issue))
        assertEquals("repo:toga4/octavo a", SearchRequest("a", octavo).toCodeQuery())
        // 括弧で囲むと、GitHub は `author:` を条件として読まない
        assertEquals("repo:toga4/octavo a author:hana-k", SearchRequest("a author:hana-k", octavo).toCommitQuery())
    }

    /** リポジトリの中を探しているときは、ほかの場所の条件を捨てる。行にリポジトリの名前を出さず、混ざっても気付けないためである */
    @Test
    fun staysInRepository() {
        assertEquals("repo:toga4/octavo a", SearchRequest("repo:nagi/web a", octavo).toCodeQuery())
        assertEquals("repo:toga4/octavo a", SearchRequest("a org:nagi ", octavo).toCommitQuery())
        assertEquals("repo:nagi/web a", SearchRequest("repo:nagi/web a").toCodeQuery())
    }

    /** 記号の付いた言葉をそのまま送ると、コードの検索は何も見つけないか、エラーを返す */
    @Test
    fun dropsSymbolsFromCode() {
        assertEquals("main  ", "main()".toCodeWords())
        assertEquals("a  b  c ", "a, b; c=".toCodeWords())
        assertEquals("path:src/a.kt List<Item> a.b", "path:src/a.kt List<Item> a.b".toCodeWords())
        val conditions = "a language:c++ size:>=100 in:file,path"
        assertEquals(conditions, conditions.toCodeWords())
        assertEquals("a ", "a language:".toCodeWords())
    }

    /** 引用符の中は、記号も含めて、書いたとおりに探せる */
    @Test
    fun keepsQuotedCode() {
        assertEquals("\"fun main(\" a ", "\"fun main(\" a(".toCodeWords())
        assertEquals("\"val a = \\\"b\\\"\" c", "\"val a = \\\"b\\\"\" c".toCodeWords())
        assertEquals(" fun main ", "\"fun main(".toCodeWords())
    }

    /** 名前だけなら言葉のまま、ほかは、書いたとおりに探す言葉にする */
    @Test
    fun searchesSelectedCodeAsWritten() {
        assertEquals("searchPage", " searchPage\n".toCodePhrase())
        assertEquals("\"fun main(\"", "\n    fun main(\n    a: Int,".toCodePhrase())
        assertEquals("\"val a = \\\"b\\\"\"", "val a = \"b\"".toCodePhrase())
        assertEquals("", " \n".toCodePhrase())
        assertEquals("\"split('\\\\')\"", "split('\\')".toCodePhrase())
        // GitHub が受け付ける長さに収める
        assertEquals(
            "\"${List(40) { "abcd" }.joinToString(" ")}\"",
            List(80) { "abcd" }.joinToString(" ").toCodePhrase(),
        )
    }

    /** 選んだコードは、検索の条件や、引用の終わりに見えるものを含んでいても、変えずに送る */
    @Test
    fun sendsSelectedCodeUnchanged() {
        val codes = listOf("gh search prs repo:nagi/web --json", "x = \"user:hana-k\"", "'\\\\' -> index += 2", "a \\")
        for (code in codes) {
            val phrase = code.toCodePhrase()

            assertEquals("repo:toga4/octavo $phrase", SearchRequest(phrase, octavo).toCodeQuery())
        }
    }
}
