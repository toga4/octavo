package dev.clomie.octavo.core.anchor

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import dev.clomie.octavo.core.github.ItemAnchor
import dev.clomie.octavo.core.listing.PagedList
import kotlinx.serialization.builtins.nullable

/** リンクが指す文か出来事を、一覧の中で見せる途中の様子と、見せた後に付ける印 */
@Stable
class AnchorState internal constructor(
    sought: MutableState<ItemAnchor?>,
    marked: MutableState<String?>,
) {
    /** これから見せるもの。見せるか、無いと分かったら null に戻す */
    var sought by sought
        private set

    /** リンクが指していた文か出来事の ID */
    internal var marked by marked
        private set

    /** 見せる文が、長い会話の途中にあって、まだ画面に無いことがある */
    private var isRevealed by mutableStateOf(true)

    fun seek(anchor: ItemAnchor) {
        sought = anchor
        marked = null
    }

    /** 番号で指していた出来事を、[id] で探す。その番号の出来事が無ければ、[id] は null */
    fun resolve(id: String?) {
        if (id == null) finish(null) else sought = ItemAnchor(id)
    }

    /** 文か出来事 [id] を、これから初めて見せる。後から利用者が畳んだものは、もう一度開かない */
    internal fun isRevealing(id: String): Boolean = !isRevealed && marked == id

    internal fun finish(id: String?) {
        sought = null
        marked = id
        isRevealed = id == null
    }

    internal fun revealed() {
        isRevealed = true
    }
}

/** [initial] を探し始め、後から頼まれた [requested] も探す。受け取ったら [onSeek] を呼ぶ */
@Composable
fun rememberAnchorState(
    initial: ItemAnchor? = null,
    requested: ItemAnchor? = null,
    onSeek: () -> Unit = {},
): AnchorState {
    val sought =
        rememberSerializable(stateSerializer = ItemAnchor.serializer().nullable) { mutableStateOf(initial) }
    val marked = rememberSaveable { mutableStateOf<String?>(null) }
    val state = remember(sought, marked) { AnchorState(sought, marked) }
    val currentOnSeek by rememberUpdatedState(onSeek)
    LaunchedEffect(state, requested) {
        if (requested == null) return@LaunchedEffect
        state.seek(requested)
        currentOnSeek()
    }
    return state
}

/** 一覧の中の、リンクが指す所 */
data class AnchorTarget(
    /** 一覧の項目の番号 */
    val index: Int,
    /** 文か出来事の ID。文は、1 つの項目にいくつも入っていることがある */
    val id: String,
)

/** リンクが指すものを探す一覧の、読み込みの進み具合 */
enum class SoughtList { Reading, Failed, Complete }

/**
 * リンクが指す [target] を、[list] の上から 3 分の 1 に見せ、[onFind] を呼ぶ。最後まで読んでも無ければ、探すのをやめる。
 *
 * 探している間は true を返す。後から見せる位置が動かないように、その間は [list] に中身を並べない。
 */
@Composable
fun AnchorState.rememberSeeking(
    list: LazyListState,
    target: AnchorTarget?,
    progress: SoughtList,
    onFind: () -> Unit,
): Boolean {
    val anchor = sought ?: return false
    // 高さが決まる前に送ると、指す所が、上に残る見出しの裏に隠れる
    val height by remember(list) { derivedStateOf { list.layoutInfo.viewportSize.height } }
    val isOver = if (target == null) progress == SoughtList.Complete && anchor.event == null else height > 0
    if (isOver) {
        SideEffect {
            if (target != null) {
                list.requestScrollToItem(target.index, -height / 3)
                onFind()
            }
            finish(target?.id)
        }
    }
    return !isOver && progress != SoughtList.Failed
}

/** 少しずつ読む [pages] の中で、[rememberSeeking] と同じように見せる。見つかるまで [onReadMore] で続きを読む */
@Composable
fun AnchorState.rememberSeekingIn(
    pages: PagedList<*>?,
    list: LazyListState,
    target: AnchorTarget?,
    /** 一覧を読めなかった */
    hasFailed: Boolean,
    onReadMore: () -> Unit,
    onFind: () -> Unit = {},
    /** [pages] を最後まで読んでも、まだ見つかるかもしれない */
    isResolving: Boolean = false,
): Boolean {
    val progress =
        when {
            hasFailed -> SoughtList.Failed

            // 続きを読むのをやり直したときに、見せている本文を隠さないように、探すのをやめる
            pages?.moreError != null -> SoughtList.Complete

            pages == null || pages.nextPage != null || isResolving -> SoughtList.Reading

            else -> SoughtList.Complete
        }
    val isSeeking = rememberSeeking(list, target, progress, onFind)
    val currentOnReadMore by rememberUpdatedState(onReadMore)
    LaunchedEffect(isSeeking, pages) { if (isSeeking && target == null && pages?.nextPage != null) currentOnReadMore() }
    return isSeeking
}
