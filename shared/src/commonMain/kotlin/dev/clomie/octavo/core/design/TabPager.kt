package dev.clomie.octavo.core.design

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 見出しの [TabStrip] と、本文の [TabPager] が共有する、選んだタブ。
 *
 * タブを押しても、本文を左右にスライドしても、同じページの動きでタブが変わる。
 */
@Stable
class TabPagerState<T> internal constructor(
    internal val tabs: List<T>,
    internal val pager: PagerState,
    private val scope: CoroutineScope,
) {
    val selected: T get() = tabs[pager.currentPage]

    /** 指で動かしている途中も含めた、ページの位置。隣へ動くと 1 増える */
    internal val position: Float get() = pager.currentPage + pager.currentPageOffsetFraction

    fun select(tab: T) {
        scope.launch { pager.animateScrollToPage(tabs.indexOf(tab)) }
    }
}

/** 画面を作り直しても、選んだタブを復元する */
@Composable
fun <T> rememberTabPagerState(
    tabs: List<T>,
    initial: T = tabs.first(),
): TabPagerState<T> {
    val pager = rememberPagerState(initialPage = tabs.indexOf(initial)) { tabs.size }
    val scope = rememberCoroutineScope()
    return remember(tabs, pager, scope) { TabPagerState(tabs, pager, scope) }
}

/** タブごとの本文を、左右のスライドで切り替える。見えているタブだけを組み立てる */
@Composable
fun <T> TabPager(
    state: TabPagerState<T>,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    HorizontalPager(state.pager, modifier) { page -> content(state.tabs[page]) }
}
