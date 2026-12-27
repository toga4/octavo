package dev.clomie.octavo.core.find

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import dev.clomie.octavo.core.design.TabPagerState
import kotlinx.coroutines.flow.drop

/** タブの中身を探す操作。それぞれのタブの中身が渡し、タブの上のバーが使う */
@Stable
class TabFinds<T> internal constructor(
    private val tabs: TabPagerState<T>,
) {
    /** 中身を見せている間だけある */
    private val finds = mutableStateMapOf<T, FindControl>()

    /** 見ているタブの中を探す操作。探せなければ null */
    val current: FindControl? get() = finds[tabs.target]

    /** [tab] の中身を見せている間、上のバーで [find] を使えるようにする */
    @Composable
    fun Hold(
        tab: T,
        find: FindControl?,
    ) = DisposableEffect(tab, find) {
        if (find != null) finds[tab] = find
        onDispose { finds.remove(tab) }
    }

    /** タブを替えたら、検索を閉じる */
    internal suspend fun closeOnMove() =
        snapshotFlow { tabs.target }.drop(1).collect {
            finds.values.filter { find -> find.finding.isOpen }.forEach { find -> find.onFind(FindAction.Close) }
        }
}

@Composable
fun <T> rememberTabFinds(tabs: TabPagerState<T>): TabFinds<T> {
    val finds = remember(tabs) { TabFinds(tabs) }
    LaunchedEffect(finds) { finds.closeOnMove() }
    return finds
}
