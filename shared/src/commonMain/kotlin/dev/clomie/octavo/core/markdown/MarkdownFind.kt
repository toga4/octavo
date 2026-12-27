package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import dev.clomie.octavo.core.find.FindMarks
import dev.clomie.octavo.core.find.FindScroll
import dev.clomie.octavo.core.find.Finding
import dev.clomie.octavo.core.find.revealShown

/**
 * 見つけた文の場所。本文を読み直しても、同じ所にある文なら等しい。
 *
 * 描く側は、同じ文字の別の文と区別するため、[spans] が同じ実体かどうかで見分ける。
 */
internal class MarkdownPlace(
    /** 一覧の項目 ([FindableItem.key]) */
    val item: Any,
    /** 項目の中での、文の番号 */
    private val index: Int,
    val spans: List<MarkdownSpan>,
    /** 文を囲む折りたたみ */
    val folds: List<MarkdownBlock.Details>,
) {
    override fun equals(other: Any?) = other is MarkdownPlace && item == other.item && index == other.index

    override fun hashCode() = item.hashCode() * HASH + index

    private companion object {
        const val HASH = 31
    }
}

/** 本文の中の検索を、描く側に伝える */
@Stable
internal class MarkdownFind(
    private val state: State<Finding<MarkdownPlace>>,
    val scroll: FindScroll,
) {
    /** 今描いている文 */
    private val drawn = mutableSetOf<DrawnTextNode>()

    /** [spans] の文に付ける色。無ければ null */
    fun marksOf(spans: List<MarkdownSpan>): FindMarks? = state.value.marksWhere { it.spans === spans }

    /** 今見せている所が [isInside] に合い、まだ見せ終えていなければ、その回。そうでなければ 0 */
    fun serialToShow(isInside: (MarkdownPlace) -> Boolean): Int {
        val finding = state.value
        val place = finding.shown?.place ?: return 0
        return if (isInside(place) && !scroll.isRevealed(finding.serial)) finding.serial else 0
    }

    /** 画面に見えている文 */
    fun visible(): List<List<MarkdownSpan>> = drawn.mapNotNull { it.firstVisible() }

    fun add(node: DrawnTextNode) {
        val _ = drawn.add(node)
    }

    fun remove(node: DrawnTextNode) {
        val _ = drawn.remove(node)
    }
}

/** 今見せている所が [isInside] に合えば、隠れている中身を [onOpen] で開く。利用者が後から閉じたら、閉じたままにする */
@Composable
internal fun OpenForFound(
    find: MarkdownFind?,
    isInside: (MarkdownPlace) -> Boolean,
    onOpen: () -> Unit,
) {
    val serial = find?.serialToShow(isInside) ?: return
    val currentOnOpen by rememberUpdatedState(onOpen)
    LaunchedEffect(serial) { if (serial > 0) currentOnOpen() }
}

/** [lines] を並べて書いた [text] の中に、今見せている所があれば、そこまで送る。[find] が無ければ何もしない */
@Composable
internal fun Modifier.followFound(
    find: MarkdownFind?,
    lines: List<List<MarkdownSpan>>,
    text: AnnotatedString,
    layout: () -> TextLayoutResult?,
): Modifier {
    if (find == null) return this
    return revealShown(text, layout, find.scroll, isNested = true).then(DrawnTextElement(find, lines, layout))
}

private class DrawnTextElement(
    private val find: MarkdownFind,
    private val lines: List<List<MarkdownSpan>>,
    private val layout: () -> TextLayoutResult?,
) : ModifierNodeElement<DrawnTextNode>() {
    override fun create() = DrawnTextNode(find, lines, layout)

    override fun update(node: DrawnTextNode) {
        node.lines = lines
        node.layout = layout
    }

    override fun equals(other: Any?) = this === other

    override fun hashCode() = find.hashCode()
}

/** 描いている文を [find] に伝える。位置は、送るたびには調べず、探し始めるときにだけ調べる */
internal class DrawnTextNode(
    private val find: MarkdownFind,
    var lines: List<List<MarkdownSpan>>,
    var layout: () -> TextLayoutResult?,
) : Modifier.Node() {
    override fun onAttach() = find.add(this)

    override fun onDetach() = find.remove(this)

    /** 見えている最初の行。見えていなければ null */
    fun firstVisible(): List<MarkdownSpan>? {
        val text = layout() ?: return null
        val here = requireLayoutCoordinates()
        val root = here.findRootCoordinates()
        val visible = root.localBoundingBoxOf(here)
        if (visible.isEmpty) return null
        if (lines.size == 1) return lines.single()
        return lines.getOrNull(text.getLineForVerticalPosition(here.localPositionOf(root, visible.topLeft).y))
    }
}
