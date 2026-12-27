package dev.clomie.octavo.core.find

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.HorizontalOffset
import kotlinx.coroutines.flow.first

/**
 * 今見せている所まで送る。まず [ShowFound] が行を画面に入れ、[revealShown] が行の中の位置を合わせる。
 *
 * 利用者が別の所へ送った後や、別の画面から戻った後に、もう一度送らないように、送り終えた回 ([Finding.serial]) を覚える。
 */
@Stable
class FindScroll internal constructor(
    private var listed: Int = 0,
    private var revealed: Int = 0,
) {
    /** 一覧の下の、右下のボタンやキーボードに隠れる高さ (px) */
    internal var covered = 0

    internal suspend fun list(
        serial: Int,
        scroll: suspend () -> Unit,
    ) {
        if (serial == 0 || serial == listed) return
        scroll()
        listed = serial
    }

    internal suspend fun reveal(
        serial: Int,
        scroll: suspend () -> Unit,
    ) {
        if (serial == 0 || serial == revealed) return
        scroll()
        revealed = serial
    }

    internal companion object {
        val Saver =
            listSaver<FindScroll, Int>(
                save = { listOf(it.listed, it.revealed) },
                restore = { (listed, revealed) -> FindScroll(listed, revealed) },
            )
    }
}

@Composable
fun rememberFindScroll(): FindScroll = rememberSaveable(saver = FindScroll.Saver) { FindScroll() }

/** 一覧の 1 つの項目 */
class ListItem(
    val index: Int,
    val key: Any,
)

/** 今見せている所の項目が画面に無ければ、画面の上から 3 分の 1 に見せる */
@Composable
fun ShowFound(
    finding: Finding<*>,
    scroll: FindScroll,
    list: LazyListState,
    /** 今見せている所の項目 */
    itemOf: () -> ListItem?,
) {
    val currentItemOf by rememberUpdatedState(itemOf)
    LaunchedEffect(finding.serial) {
        scroll.covered = list.layoutInfo.afterContentPadding
        scroll.list(finding.serial) {
            val item = currentItemOf() ?: return@list
            // 画面を作り直した直後は、まだ高さが決まっていない。そのまま送ると、行が見出しの裏に隠れる
            val height = snapshotFlow { list.layoutInfo.viewportSize.height }.first { it > 0 }
            if (list.layoutInfo.visibleItemsInfo.none { it.key == item.key }) list.scrollToItem(item.index, -height / 3)
        }
    }
}

/**
 * [text] に今見せている所があれば、上に残る見出しと右下のボタンに隠れない所まで、縦に送る。
 *
 * 横に送る行では、[sideways] も動かす。
 */
@Composable
fun Modifier.revealShown(
    text: AnnotatedString,
    layout: () -> TextLayoutResult?,
    scroll: FindScroll,
    sideways: HorizontalOffset? = null,
): Modifier {
    val mark = remember(text) { text.shownMark() } ?: return this
    val requester = remember { BringIntoViewRequester() }
    val density = LocalDensity.current
    val current = layout()
    LaunchedEffect(mark, current) {
        if (current == null || mark.end > current.layoutInput.text.length) return@LaunchedEffect
        scroll.reveal(mark.item.toInt()) {
            val first = current.getBoundingBox(mark.start)
            val last = current.getBoundingBox(mark.end - 1)
            sideways?.reveal(first.left, last.right)
            // 横は sideways が送る。幅を渡すと、外側のタブのページまで動く
            with(density) {
                val below = maxOf(BottomSpace.toPx(), scroll.covered + Margin.toPx())
                requester.bringIntoView(Rect(0f, first.top - TopSpace.toPx(), 1f, last.bottom + below))
            }
        }
    }
    return bringIntoViewRequester(requester)
}

/** 上に残る、ステップやファイルの見出しの高さ */
private val TopSpace = 48.dp

/** 右下の、前と次へ移るボタンの高さ */
private val BottomSpace = 76.dp

/** 下に隠れる所と、見つけた言葉との間 */
private val Margin = 12.dp
