package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.clomie.octavo.Stage
import dev.clomie.octavo.stage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * 画面の遷移の途中でも下の画面が透けないことと、戻るときの動きの向きを確かめる。
 *
 * 画面 [FIRST] は全体を [FIRST_MARK] で塗り、画面 [SECOND] は上端の帯だけを [SECOND_MARK] で塗る。
 * どちらも背景を持たないため、背景を敷くのが [ScreenNavDisplay] だけなら、[SECOND] の下に [FIRST_MARK] は見えない。
 */
class ScreenNavDisplayTest {
    private val stack = mutableStateListOf(FIRST)
    private lateinit var back: DirectNavigationEventInput

    @Composable
    private fun Display() {
        val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
        back = remember { DirectNavigationEventInput().also(dispatcher::addInput) }
        ScreenNavDisplay(stack, onBack = { stack.removeLastOrNull() }) { key ->
            Box(
                Modifier.fillMaxSize().drawBehind {
                    if (key == FIRST) drawAll(Color(FIRST_MARK)) else drawBand(Color(SECOND_MARK))
                },
            )
        }
    }

    private fun DrawScope.drawAll(color: Color) = drawRect(color)

    private fun DrawScope.drawBand(color: Color) = drawRect(color, size = Size(size.width, size.height / BAND))

    @Test
    fun hidesFirstBehindSecondWhilePushing() =
        stage(content = { Display() }) {
            advance(SETTLE)
            stack += SECOND

            advance(100)

            assertSecondIsOpaque()
            advance(SETTLE)
            assertEquals(DARK_BACKGROUND, colorAt(0.5f, 0.5f))
        }

    @Test
    fun hidesFirstBehindSecondWhilePopping() =
        stage(content = { Display() }) {
            stack += SECOND
            advance(SETTLE)

            stack.removeLast()
            advance(100)

            assertSecondIsOpaque()
            advance(SETTLE)
            assertEquals(FIRST_MARK, colorAt(0.5f, 0.5f))
        }

    @Test
    fun slidesWithFingerWhilePredictiveBack() =
        stage(content = { Display() }) {
            stack += SECOND
            advance(SETTLE)

            pull(NavigationEvent.EDGE_LEFT, progress = 0.4f)

            assertSecondIsOpaque()
            // 指の進み具合に比例して、右へずれる
            val band = row(BAND_Y)
            assertEquals(0.4f, band.indexOfFirst { it == SECOND_MARK } / band.size.toFloat(), absoluteTolerance = 0.01f)
        }

    @Test
    fun keepsSlidingAfterFingerIsReleased() =
        stage(content = { Display() }) {
            stack += SECOND
            advance(SETTLE)
            pull(NavigationEvent.EDGE_LEFT, progress = 0.4f)

            back.backCompleted()
            advance(32)

            // 指を離すと画面は戻った扱いになるが、見た目は急に消えず、続きを滑って出ていく
            assertEquals(listOf(FIRST), stack.toList())
            assertSecondIsOpaque()
            advance(SETTLE)
            assertEquals(FIRST_MARK, colorAt(0.5f, 0.5f))
        }

    @Test
    fun returnsWhenFingerIsReleasedEarly() =
        stage(content = { Display() }) {
            stack += SECOND
            advance(SETTLE)
            pull(NavigationEvent.EDGE_LEFT, progress = 0.2f)

            back.backCancelled()
            advance(SETTLE)

            assertEquals(listOf(FIRST, SECOND), stack.toList())
            assertEquals(DARK_BACKGROUND, colorAt(0.5f, 0.5f))
        }

    /** どの端から引いても、画面は右へ動き続けて出ていく */
    @Test
    fun leavesToRightFromEveryEdge() {
        for (edge in listOf(NavigationEvent.EDGE_LEFT, NavigationEvent.EDGE_RIGHT, NavigationEvent.EDGE_NONE)) {
            stage(content = { Display() }) {
                stack += SECOND
                advance(SETTLE)

                pull(edge, progress = 0.2f)
                val lefts = mutableListOf(leftOfSecond())
                back.backCompleted()
                repeat(3) {
                    advance(48)
                    lefts += leftOfSecond()
                }

                assertTrue(lefts.first() > 0, "端 $edge から引いたときに、右へ動いていない ($lefts)")
                assertEquals(lefts.sorted().distinct(), lefts, "端 $edge から引いた後に、右へ動き続けていない")
                advance(SETTLE)
                assertEquals(FIRST_MARK, colorAt(0.5f, BAND_Y))
            }
        }
    }

    /** 画面の中に入れた [ScreenNavDisplay] が、外の画面より先に「戻る」を受ける */
    @Test
    fun handlesBackInNestedDisplayFirst() {
        val inner = mutableStateListOf(FIRST, SECOND)
        stack += SECOND
        stage(
            content = {
                val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
                back = remember { DirectNavigationEventInput().also(dispatcher::addInput) }
                ScreenNavDisplay(stack, onBack = { stack.removeLastOrNull() }) { key ->
                    if (key == SECOND) {
                        ScreenNavDisplay(inner, onBack = { inner.removeLastOrNull() }) { Box(Modifier.fillMaxSize()) }
                    }
                }
            },
        ) {
            advance(SETTLE)

            back.backStarted(NavigationEvent())
            back.backCompleted()
            advance(SETTLE)
            assertEquals(listOf(listOf(FIRST, SECOND), listOf(FIRST)), listOf(stack.toList(), inner.toList()))

            back.backStarted(NavigationEvent())
            back.backCompleted()
            advance(SETTLE)
            assertEquals(listOf(listOf(FIRST), listOf(FIRST)), listOf(stack.toList(), inner.toList()))
        }
    }

    private fun Stage.pull(
        edge: Int,
        progress: Float,
    ) {
        back.backStarted(NavigationEvent(swipeEdge = edge))
        back.backProgressed(NavigationEvent(swipeEdge = edge, progress = progress))
        advance(48)
    }

    private fun Stage.leftOfSecond() = row(BAND_Y).indexOfFirst { it == SECOND_MARK }

    /** 上端の帯で [SECOND] の範囲を調べ、その範囲に [FIRST] の色が透けていないことを確かめる。[FIRST] は、その外には見えている */
    private fun Stage.assertSecondIsOpaque() {
        val band = row(BAND_Y)
        val body = row(0.5f)
        val covered = band.indices.filter { band[it] == SECOND_MARK }
        assertNotEquals(emptyList(), covered)
        assertEquals(emptyList(), covered.filter { body[it] == FIRST_MARK })
        assertTrue(FIRST_MARK in body, "下の画面が見えていない")
    }

    private companion object {
        const val FIRST = "first"
        const val SECOND = "second"
        const val SETTLE = 600L
        const val BAND = 10f

        /** [SECOND] の帯の高さの中にある位置 */
        const val BAND_Y = 0.02f
        const val FIRST_MARK = 0xFFFF0000.toInt()
        const val SECOND_MARK = 0xFF0000FF.toInt()
        const val DARK_BACKGROUND = 0xFF10151B.toInt()
    }
}
