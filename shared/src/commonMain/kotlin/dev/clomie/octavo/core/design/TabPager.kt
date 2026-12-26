package dev.clomie.octavo.core.design

import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 見出しの [TabStrip] と、本文の [TabPager] が共有する、選んだタブ。
 *
 * タブを押しても、本文を左右にスライドしても、同じページの動きでタブが変わる。
 */
@Stable
class TabPagerState<T> internal constructor(
    internal val tabs: List<T>,
    internal val pager: PagerState,
    /** 見えていないタブの、見ていた位置など。[TabPager] を隠している間も残す */
    internal val pages: SaveableStateHolder,
    private val scope: CoroutineScope,
) {
    val selected: T get() = tabs[pager.currentPage]

    /** 移る先のタブ。動きが終われば [selected] と同じになる */
    val target: T get() = tabs[pager.targetPage]

    /** 最後に動きが止まったタブ */
    val settled: T get() = tabs[pager.settledPage]

    /** 指で動かしている途中も含めた、ページの位置。隣へ動くと 1 増える */
    internal val position: Float get() = pager.currentPage + pager.currentPageOffsetFraction

    /** [TabPager] が画面にある */
    internal var isShown = false

    /** 離れたタブを選んで移る間に、通り過ぎるだけのページ */
    private var passed by mutableStateOf(IntRange.EMPTY)

    fun select(tab: T) {
        val page = tabs.indexOf(tab)
        if (isShown) {
            scope.launch { moveTo(page) }
        } else {
            // 動かすページが無く、動きが始まらない
            pager.requestScrollToPage(page)
        }
    }

    private suspend fun moveTo(page: Int) {
        val between = minOf(pager.currentPage, page) + 1..<maxOf(pager.currentPage, page)
        passed = between
        try {
            pager.animateScrollToPage(page)
        } finally {
            // 動いている間に別のタブを選んだら、その動きが決めた範囲を残す
            if (passed === between) passed = IntRange.EMPTY
        }
    }

    /**
     * [page] の中身を組み立てる。
     *
     * Pager は、隣のタブも先に組み立てることがある。見る前に、読み込みや「戻る」の受け取りを始めないようにする。
     */
    internal fun composes(page: Int): Boolean = abs(position - page) < 1f && page !in passed
}

/** 画面を作り直しても、選んだタブを復元する */
@Composable
fun <T> rememberTabPagerState(
    tabs: List<T>,
    initial: T = tabs.first(),
): TabPagerState<T> {
    val pager = rememberPagerState(initialPage = tabs.indexOf(initial)) { tabs.size }
    val pages = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    return remember(tabs, pager, pages, scope) { TabPagerState(tabs, pager, pages, scope) }
}

/** タブごとの本文を、左右のスライドで切り替える。見えているタブだけを組み立て、離れたタブへ移る間に通り過ぎるタブは組み立てない */
@Composable
fun <T> TabPager(
    state: TabPagerState<T>,
    modifier: Modifier = Modifier,
    /** false なら、タブを押したときにだけ切り替える */
    isSwipeable: Boolean = true,
    content: @Composable (T) -> Unit,
) {
    DisposableEffect(state) {
        state.isShown = true
        onDispose { state.isShown = false }
    }
    val fling = PagerDefaults.flingBehavior(state.pager)
    val default = PagerDefaults.pageNestedScrollConnection(state.pager, Orientation.Horizontal)
    HorizontalPager(
        state.pager,
        modifier,
        flingBehavior = fling,
        userScrollEnabled = isSwipeable,
        pageNestedScrollConnection =
            remember(state.pager, fling, default) { SidewaysHandoff(state.pager, fling, default) },
    ) { page ->
        val isComposed by remember(state, page) { derivedStateOf { state.composes(page) } }
        if (isComposed) state.pages.SaveableStateProvider(page) { content(state.tabs[page]) }
    }
}

/**
 * 中身を横に送る動きと、ページの動きを分ける。
 *
 * 指を置いてから離すまでに中身を横に送ったら、端まで送った後も、その指ではページを動かさない。
 * 中身がその向きの端にあれば、初めからページを動かす。
 */
private class SidewaysHandoff(
    private val pager: PagerState,
    private val fling: FlingBehavior,
    private val default: NestedScrollConnection,
) : NestedScrollConnection by default {
    /** 今の指で、中身を横に送った */
    private var isContentMoved = false

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source == NestedScrollSource.UserInput) {
            if (consumed.x != 0f) isContentMoved = true
            if (isContentMoved) return available.copy(y = 0f)
        }
        return default.onPostScroll(consumed, available, source)
    }

    /** 横に送れる中身は、端にあっても指の動きを先に受け取る。標準の動きは、その指を離したときの勢いを捨てるため、ここで使う */
    override suspend fun onPreFling(available: Velocity): Velocity {
        isContentMoved = false
        if (pager.isScrollInProgress || pager.currentPageOffsetFraction == 0f) return Velocity.Zero
        pager.scroll { with(fling) { val _ = performFling(-available.x) } }
        return available.copy(y = 0f)
    }
}
