package dev.clomie.octavo.core.design

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first

/**
 * 入力欄やキーボードで一覧が短くなり、[index] の項目の下の端が隠れていたら、見えるまで送る。
 *
 * [height] は、項目の上の端から数えた、見せる高さ。null なら、項目の全体を見せる。
 */
internal suspend fun LazyListState.showWholeItem(
    index: Int,
    height: Int? = null,
) {
    if (layoutInfo.visibleItemsInfo.isEmpty()) return
    val item = layoutInfo.visibleItemsInfo.find { it.index == index }
    val bottom = layoutInfo.viewportEndOffset
    when {
        item != null -> scrollBy((item.offset + (height ?: item.size) - bottom).coerceAtLeast(0).toFloat())
        index > firstVisibleItemIndex -> scrollToItem(index, -bottom / 2)
    }
}

/** [index] の項目を、前の項目も見えるように、画面の上から 3 分の 1 に見せる */
internal suspend fun LazyListState.showInUpperThird(index: Int) {
    // 画面を作り直した直後は、まだ高さが決まっていない。そのまま送ると、項目が見出しの裏に隠れる
    val height = snapshotFlow { layoutInfo.viewportSize.height }.first { it > 0 }
    requestScrollToItem(index, -height / 3)
}

/** 入力欄やキーボードで一覧が短くなっても、[index] 番目の項目が隠れないように送る。無ければ、[index] は負 */
@Composable
internal fun KeepItemVisible(
    list: LazyListState,
    index: Int,
) = LaunchedEffect(list, index) {
    if (index >= 0) snapshotFlow { list.layoutInfo.viewportSize.height }.collect { list.showWholeItem(index) }
}
