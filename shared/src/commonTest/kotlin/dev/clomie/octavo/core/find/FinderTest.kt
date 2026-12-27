package dev.clomie.octavo.core.find

import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import dev.clomie.octavo.core.design.DarkOctavoColors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FinderTest {
    private var lines = listOf("a test", "none", "Test and test")
    private var finding = Finding<Int>()
    private var first = 0

    /** 探した言葉 */
    private val asked = mutableListOf<String>()

    @Test
    fun findsEveryOccurrence() {
        assertEquals(listOf(0..3, 9..12), "Test and test".occurrencesOf("test"))
        // 重なる所は、1 つと数える
        assertEquals(listOf(0..1, 2..3), "aaaaa".occurrencesOf("aa"))
        assertEquals(emptyList(), "test".occurrencesOf(""))
    }

    /** 1 行に 2 つあれば、どちらへも移る。最後の次は、最初に戻る */
    @Test
    fun movesAround() =
        runTest {
            val finder = finder()
            finder.perform(FindAction.Search("test"))
            assertFalse(finding.isDone)
            advanceUntilIdle()

            assertTrue(finding.isDone)
            assertEquals(Hit(0, 2..5), finding.shown)
            finder.perform(FindAction.Move(-1))
            assertEquals(Hit(2, 9..12), finding.shown)
            finder.perform(FindAction.Move(1))
            finder.perform(FindAction.Move(1))
            assertEquals(Hit(2, 0..3), finding.shown)
            assertEquals(4, finding.serial)
        }

    /** 続けて打つと、前の言葉を探すのをやめる */
    @Test
    fun keepsOnlyLastWord() =
        runTest {
            val finder = finder()
            finder.perform(FindAction.Search("t"))
            finder.perform(FindAction.Search("te"))
            finder.perform(FindAction.Search("te"))
            advanceUntilIdle()

            assertEquals(listOf("te"), asked)
            assertEquals("te", finding.word)
        }

    /** 見ている所より後ろから見せ始める */
    @Test
    fun startsFromVisiblePlace() =
        runTest {
            first = 1
            finder().perform(FindAction.Search("test"))
            advanceUntilIdle()

            assertEquals(Hit(2, 0..3), finding.shown)
        }

    /** 中身が変わっても、見せている所が残っていれば、送り直さない */
    @Test
    fun keepsShownPlaceAfterRefresh() =
        runTest {
            val finder = finder()
            finder.refresh()
            finder.perform(FindAction.Search("test"))
            advanceUntilIdle()
            finder.perform(FindAction.Move(1))
            val serial = finding.serial

            lines = listOf("test first") + lines.drop(1)
            finder.refresh()
            advanceUntilIdle()
            assertEquals(Hit(2, 0..3) to serial, finding.shown to finding.serial)

            lines = listOf("test")
            finder.refresh()
            advanceUntilIdle()
            assertNull(finding.shown)
            finder.perform(FindAction.Move(1))
            assertEquals(Hit(0, 0..3), finding.shown)
        }

    /** 同じ場所の文が変わって位置がずれたら、その文の初めの 1 つを見せたままにする */
    @Test
    fun keepsShownPlaceWhenTextShifts() =
        runTest {
            val finder = finder()
            finder.perform(FindAction.Search("test"))
            advanceUntilIdle()
            finder.perform(FindAction.Move(1))

            lines = lines.take(2) + "A longer test"
            finder.refresh()
            advanceUntilIdle()

            assertEquals(Hit(2, 9..12), finding.shown)
        }

    /** 別の画面から戻り、番号だけが残っていれば、送り直さずに同じ番号の所を見せる。数が減っていれば、最後の所にする */
    @Test
    fun restoresShownPlace() =
        runTest {
            finding = Finding("test", current = 1, serial = 5)
            finder().refresh()
            advanceUntilIdle()
            assertEquals(Hit(2, 0..3) to 5, finding.shown to finding.serial)

            finding = Finding("test", current = 9, serial = 5)
            finder().refresh()
            advanceUntilIdle()
            assertEquals(Hit(2, 9..12), finding.shown)
        }

    /** 閉じると、途中の計算の結果を見せない。続けて開いても、送った回を数え直さない */
    @Test
    fun closes() =
        runTest {
            val finder = finder()
            finder.perform(FindAction.Search("test"))
            advanceUntilIdle()
            finder.perform(FindAction.Search("none"))
            finder.perform(FindAction.Close)
            advanceUntilIdle()

            assertEquals(Finding(serial = 1), finding)
            // 画面の側が検索を閉じた後に、途中の計算が終わっても見せない
            finder.perform(FindAction.Search("test"))
            finding = Finding()
            advanceUntilIdle()
            assertEquals(Finding(), finding)
        }

    @Test
    fun marksWords() {
        val marks = Finding("test", listOf(Hit(0, 9..12)), isDone = true, current = 0, serial = 3).marksAt(0)
        val highlights = marks?.highlightsIn("Test and test", DarkOctavoColors).orEmpty()

        assertEquals(listOf(0..3 to null, 9..12 to 3), highlights.map { it.range to it.serial })
        val text =
            buildAnnotatedString {
                append("Test and test")
                highlights.forEach { addHighlight(it) }
            }
        assertEquals("3" to 9..<13, text.shownMark()?.let { it.item to (it.start..<it.end) })
        assertNull(Finding<Int>().marksAt(0))
    }

    /** 文が変わってから探し直すまでの間は、前の文の位置に色を付けない。文より長い範囲に付けると落ちる */
    @Test
    fun ignoresStalePlace() {
        val marks = Finding("test", listOf(Hit(0, 9..12)), isDone = true, current = 0, serial = 3).marksAt(0)

        val highlights = marks?.highlightsIn("a test", DarkOctavoColors).orEmpty()

        assertEquals(listOf(2..5 to null), highlights.map { it.range to it.serial })
    }

    /** 文字の無い所へは、行の中の位置を合わせない。文字の位置を測ると落ちる */
    @Test
    fun skipsEmptyMark() {
        val text = buildAnnotatedString { addHighlight(Highlight(0..-1, SpanStyle(), serial = 1)) }

        assertNull(text.shownMark())
    }

    private fun TestScope.finder() =
        Finder(
            this,
            StandardTestDispatcher(testScheduler),
            find = { word ->
                asked += word
                lines.flatMapIndexed { index, line -> line.occurrencesOf(word).map { Hit(index, it) } }
            },
            current = { finding },
            update = { finding = it(finding) },
            firstOf = { first },
        )
}
