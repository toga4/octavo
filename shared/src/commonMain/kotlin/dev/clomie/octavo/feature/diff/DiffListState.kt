package dev.clomie.octavo.feature.diff

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.clomie.octavo.core.design.HorizontalOffset
import dev.clomie.octavo.core.find.FindScroll
import dev.clomie.octavo.core.find.rememberFindScroll
import dev.clomie.octavo.core.settings.LineDisplay

/** 差分の、見ている位置と長い行の見せ方 */
@Stable
internal class DiffListState(
    val lazy: LazyListState,
    lineDisplay: MutableState<LineDisplay>,
    /** ファイルのパスごとの、横に送った量 */
    private val offsets: MutableMap<String, HorizontalOffset>,
    /** 見つけた言葉まで送る */
    val findScroll: FindScroll,
) {
    var lineDisplay by lineDisplay

    /** 範囲のつまみを引いている間の状態 */
    val drag = HandleDrag()

    private var lastLine by mutableStateOf<Pair<String, Int>?>(null)

    /** 選んだ範囲の最後の行 [key] の高さ。行の下に付けたコメントを含まない。測っていなければ null */
    fun lineHeightOf(key: String): Int? = lastLine?.takeIf { it.first == key }?.second

    fun measuredLine(
        key: String,
        height: Int,
    ) {
        lastLine = key to height
    }

    /** ファイルごとの、横に送った量 */
    fun offsetOf(path: String): HorizontalOffset = offsets.getOrPut(path, ::HorizontalOffset)

    /** 途中まで見ている [section] を閉じる前に、後ろのまとまりまで飛ばないように、見出しへ戻す */
    fun keepHeader(
        section: DiffSection,
        sections: List<DiffSection>,
    ) {
        val index = sections.indexOfHeader(section)
        if (section.isOpen && lazy.firstVisibleItemIndex > index) lazy.requestScrollToItem(index)
    }
}

@Composable
internal fun rememberDiffListState(initialLineDisplay: LineDisplay): DiffListState {
    val lazy = rememberLazyListState()
    val lineDisplay = rememberSaveable { mutableStateOf(initialLineDisplay) }
    val offsets = rememberSaveable(saver = OffsetsSaver) { mutableMapOf() }
    val findScroll = rememberFindScroll()
    return remember(lazy, lineDisplay, offsets, findScroll) { DiffListState(lazy, lineDisplay, offsets, findScroll) }
}

private val OffsetsSaver =
    mapSaver<MutableMap<String, HorizontalOffset>>(
        save = { offsets -> offsets.mapValues { it.value.value }.filterValues { it > 0 } },
        restore = { saved -> saved.mapValues { HorizontalOffset(it.value as Float) }.toMutableMap() },
    )
