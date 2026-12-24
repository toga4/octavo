package dev.clomie.octavo.core.design

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.IntOffset
import androidx.navigationevent.NavigationEvent

/**
 * 画面を重ねる・戻る動き。重ねるときは新しい画面が右から滑って入り、戻るときは今の画面が右へ滑って出る。
 * 下になる画面は、幅の 1/4 だけ左にずれる。
 */
internal object ScreenMotion {
    private const val DURATION_MILLIS = 300

    /** 下の画面が左にずれる量は、画面の幅のこの分の 1 */
    private const val BEHIND_DIVISOR = 4

    /** Material の強調のイージング */
    private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    private fun slide(easing: Easing) = tween<IntOffset>(DURATION_MILLIS, easing = easing)

    fun <S> push(): AnimatedContentTransitionScope<S>.() -> ContentTransform =
        {
            val spec = slide(Emphasized)
            ContentTransform(
                targetContentEnter = slideInHorizontally(spec) { it },
                initialContentExit = slideOutHorizontally(spec) { -it / BEHIND_DIVISOR },
            )
        }

    fun <S> pop(): AnimatedContentTransitionScope<S>.() -> ContentTransform =
        {
            val spec = slide(Emphasized)
            ContentTransform(
                targetContentEnter = slideInHorizontally(spec) { -it / BEHIND_DIVISOR },
                initialContentExit = slideOutHorizontally(spec) { it },
            )
        }

    /**
     * 指で端から引く「戻る」。指の進み具合が動きの進み具合になるため、イージングを付けない。
     * 右の端から引くときは、左へ滑って出る。
     */
    fun <S> predictivePop(): AnimatedContentTransitionScope<S>.(@NavigationEvent.SwipeEdge Int) -> ContentTransform =
        { edge ->
            val direction = if (edge == NavigationEvent.EDGE_RIGHT) -1 else 1
            val spec = slide(LinearEasing)
            ContentTransform(
                targetContentEnter = slideInHorizontally(spec) { -direction * it / BEHIND_DIVISOR },
                initialContentExit = slideOutHorizontally(spec) { direction * it },
            )
        }
}
