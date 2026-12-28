package dev.clomie.octavo.core.github

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KnownTitlesTest {
    private val titles = KnownTitles()

    /** リンクの名前は、GitHub に登録された綴りと、大文字・小文字が違うことがある */
    @Test
    fun ignoresCase() {
        titles.remember("https://github.com/Toga4/Octavo/pull/42", "一つ目")

        assertEquals("一つ目", titles["https://github.com/toga4/octavo/pull/42"])
        assertNull(titles["https://github.com/toga4/octavo/pull/4"])
    }

    /** 読み直した題名は残し、先に読んだものから忘れる */
    @Test
    fun forgetsOldest() {
        titles.remember("first", "古い題名")
        titles.remember("second", "二つ目")
        titles.remember("first", "新しい題名")
        repeat(KnownTitles.MAX_TITLES - 1) { titles.remember("other-$it", "ほか") }

        assertEquals("新しい題名", titles["first"])
        assertNull(titles["second"])
    }
}
