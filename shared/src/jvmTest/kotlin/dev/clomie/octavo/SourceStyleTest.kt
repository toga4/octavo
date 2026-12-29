package dev.clomie.octavo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** ソースの書き方のうち、整形ツールが直せないものを確かめる */
class SourceStyleTest {
    /**
     * ktlint は、1 行が長すぎる条件を `==` の後ろで割る (`if (a ==` の次の行に `null`)。
     * 読めない形になるため、条件を変数に切り出すなどして、長い行を作らない。
     */
    @Test
    fun doesNotBreakComparisons() {
        val sources = File("src").walk().filter { it.extension == "kt" }.toList()

        assertEquals(emptyList(), sources.flatMap { brokenComparisons(it.path, it.readText()) })
        assertEquals(listOf("A.kt:1"), brokenComparisons("A.kt", "if (a ==\n    null\n) {"))
        assertEquals(listOf("A.kt:2"), brokenComparisons("A.kt", "val a = 1\nval b = c !=\n    d"))
        assertEquals(emptyList(), brokenComparisons("A.kt", "val ok = a == b &&\n    c"))
    }

    /** Material の `Text` は、文字を行の中心より低く書き、並べたアイコンとずれる。`core.design` の `Text` を使う */
    @Test
    fun writesTextWithOwnComponent() {
        val users =
            File("src")
                .walk()
                .filter { it.extension == "kt" && "import androidx.compose.material3.Text\n" in it.readText() }
                .toList()

        assertEquals(emptyList(), users)
    }

    /** 画面の大きさをそろえないと、Android だけで失敗するテストに、手元で気付けない */
    @Test
    fun showsAppInPhoneSize() {
        val users =
            File("src/commonTest")
                .walk()
                .filter {
                    it.extension == "kt" && it.name != "AppStage.kt" && AppContent.containsMatchIn(it.readText())
                }.toList()

        assertEquals(emptyList(), users)
    }

    /** GitHub の応答を待つアプリのテストで、項目が届く前に一覧を送ると、CI が混んでいるときに落ちる。届くまで待つ `scrollToOne` を使う */
    @Test
    fun waitsForItemsBeforeScrolling() {
        val users =
            File("src/commonTest")
                .walk()
                .filter { it.extension == "kt" && it.name != "Waiting.kt" && "performScrollToNode(" in it.readText() }
                .toList()

        assertEquals(emptyList(), users)
    }

    /** GitHub の応答を待つアプリのテストで、消える前に無いことを確かめると、CI が混んでいるときに落ちる。消えるまで待つ `waitForNone` を使う */
    @Test
    fun waitsForPartsToLeave() {
        val users =
            File("src/commonTest")
                .walk()
                .filter { it.extension == "kt" && "assertDoesNotExist(" in it.readText() }
                .toList()

        assertEquals(emptyList(), users)
    }

    /** 本文の HTML を文字のまま受け取ると、画面を描くスレッドで組み立てることになる。応答を読むときに組み立てる `MarkdownHtml` で受け取る */
    @Test
    fun receivesBodyAsMarkdown() {
        val receivers =
            File("src/commonMain")
                .walk()
                .filter { it.extension == "kt" && "bodyHTML: String" in it.readText() }
                .toList()

        assertEquals(emptyList(), receivers)
    }

    private fun brokenComparisons(
        path: String,
        source: String,
    ): List<String> =
        source.lines().withIndex().filter { (_, line) -> BrokenComparison.containsMatchIn(line) }.map { (index, _) ->
            "$path:${index + 1}"
        }

    private companion object {
        val AppContent = Regex("""setContent\s*\{\s*App\(""")
        val BrokenComparison = Regex("""(==|!=)\s*$""")
    }
}
