package dev.clomie.octavo.core.query

import kotlin.test.Test
import kotlin.test.assertEquals

class SearchGroupTest {
    /** `OR` を書いても、前に付けた条件の外を探さない */
    @Test
    fun wrapsWords() {
        assertEquals("(検索 OR repo:cli/cli)", "検索 OR repo:cli/cli".toSearchGroup())
        assertEquals("(a (b OR c))", "a (b OR c)".toSearchGroup())
    }

    /** 釣り合わない括弧は、囲んだ括弧と組になり、条件の外まで探すか、何も見つけなくなる */
    @Test
    fun dropsBrokenBrackets() {
        assertEquals("(a  OR  b)", "a) OR (b".toSearchGroup())
        assertEquals("(a (b OR c))", "(a (b OR c)".toSearchGroup())
        assertEquals("(a)", "\"a".toSearchGroup())
    }

    /** 関数の名前のように、言葉に付いた括弧と空の括弧があると、GitHub は何も見つけない */
    @Test
    fun dropsBracketsOfWords() {
        assertEquals("(main)", "main()".toSearchGroup())
        assertEquals("(main a  (b OR c))", "main(a) (b OR c)".toSearchGroup())
        assertEquals("(a)", "a (( ))".toSearchGroup())
    }

    /** 空の括弧と、値の無い条件があると、GitHub は何も見つけない */
    @Test
    fun dropsUnfinishedWords() {
        assertEquals("", " ".toSearchGroup())
        assertEquals("", "(".toSearchGroup())
        assertEquals("(a)", "a author:".toSearchGroup())
        assertEquals("(a)", "a label:\"good fi".toSearchGroup())
        assertEquals("(TypeError: a)", "TypeError: a".toSearchGroup())
    }

    /** 引用符の中の括弧は、探す文字である */
    @Test
    fun keepsQuotedBrackets() {
        assertEquals("(\"main(\")", "\"main(\"".toSearchGroup())
        assertEquals("(\"main(\"  a)", "\"main(\" (a".toSearchGroup())
    }
}
