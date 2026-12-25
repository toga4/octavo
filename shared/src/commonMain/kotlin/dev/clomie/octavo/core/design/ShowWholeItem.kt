package dev.clomie.octavo.core.design

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState

/** 入力欄やキーボードで一覧が短くなり、[index] の項目の下の端が隠れていたら、見えるまで送る */
internal suspend fun LazyListState.showWholeItem(index: Int) {
    if (layoutInfo.visibleItemsInfo.isEmpty()) return
    val item = layoutInfo.visibleItemsInfo.find { it.index == index }
    val bottom = layoutInfo.viewportEndOffset
    when {
        item != null -> scrollBy((item.offset + item.size - bottom).coerceAtLeast(0).toFloat())
        index > firstVisibleItemIndex -> scrollToItem(index, -bottom / 2)
    }
}
