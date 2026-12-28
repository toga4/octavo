package dev.clomie.octavo.core.design

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Velocity
import kotlin.math.roundToInt

/** 見出しの形 */
enum class HeaderShape {
    /** すべて見せ、中身を下へ送ると畳む */
    Whole,

    /** 中身の中を探している間に、上のバーの検索欄とタブを残す */
    Bar,

    /** 文を書いている間に、入力欄に場所を譲るため、タブだけを残す */
    Tabs,

    /** 入力欄を広げた間に、中身だけを見せる */
    Hidden,
}

/** 上へ隠せる 1 段 */
@Stable
private class Fold(
    isFolded: Boolean,
) {
    var height by mutableIntStateOf(0)

    /** 隠した量 (px)。すべて隠したら無限大にし、後から高さが決まっても、変わっても、隠したままにする */
    private var hidden by mutableFloatStateOf(if (isFolded) Float.POSITIVE_INFINITY else 0f)

    val isFolded: Boolean get() = hidden == Float.POSITIVE_INFINITY
    val offset: Float get() = hidden.coerceAtMost(height.toFloat())

    fun hide() {
        hidden = Float.POSITIVE_INFINITY
    }

    fun hideTo(offset: Float) = if (offset >= height) hide() else hidden = offset.coerceAtLeast(0f)

    /** [distance] (px) だけ隠し、隠せた量を返す。負の値は、その分だけ見せる */
    fun hideBy(distance: Float): Float {
        if (height == 0) return 0f
        val before = offset
        hideTo(before + distance)
        return offset - before
    }
}

/** [CollapsingHeader] を畳んだ量 */
@Stable
class CollapsingHeaderState internal constructor(
    isBarFolded: Boolean = false,
    isHeadingFolded: Boolean = false,
) : NestedScrollConnection {
    /** 中身を下へ送ると、題名、戻るボタンの行の順に隠す */
    private val bar = Fold(isBarFolded)
    private val heading = Fold(isHeadingFolded)

    /** 題名が隠れたため、戻るボタンの行に題名を見せる */
    val isHeadingHidden: Boolean get() = heading.isFolded

    internal val barTop: Int get() = -bar.offset.roundToInt()
    internal val headingTop: Int get() = barTop + bar.height - heading.offset.roundToInt()

    /** 中身を途中から見せるときに、題名を隠し、戻るボタンの行を見せる */
    fun foldHeading() {
        heading.hide()
        bar.hideTo(0f)
    }

    internal fun measured(
        bar: Int,
        heading: Int,
    ) {
        this.bar.height = bar
        this.heading.height = heading
    }

    /** 下へ送る前に畳む。上へ戻すときは、中身を動かす前に、戻るボタンの行を出す */
    override fun onPreScroll(
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        val distance = -available.y
        if (distance <= 0) return Offset(0f, -bar.hideBy(distance))
        val byHeading = heading.hideBy(distance)
        return Offset(0f, -(byHeading + bar.hideBy(distance - byHeading)))
    }

    /** 中身をいちばん上まで戻した後に、続けて引いた分で、題名を出す */
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = if (available.y > 0) Offset(0f, -heading.hideBy(-available.y)) else Offset.Zero

    /** 戻るボタンの行が途中まで出ていれば、近い方にそろえる */
    override suspend fun onPostFling(
        consumed: Velocity,
        available: Velocity,
    ): Velocity {
        val offset = bar.offset
        if (offset > 0 && !bar.isFolded) {
            animate(
                offset,
                if (offset <
                    bar.height / 2f
                ) {
                    0f
                } else {
                    bar.height.toFloat()
                },
            ) { value, _ -> bar.hideTo(value) }
        }
        return Velocity.Zero
    }

    internal companion object {
        val Saver =
            listSaver<CollapsingHeaderState, Boolean>(
                save = { listOf(it.bar.isFolded, it.heading.isFolded) },
                restore = { (bar, heading) -> CollapsingHeaderState(bar, heading) },
            )
    }
}

@Composable
fun rememberCollapsingHeaderState(): CollapsingHeaderState =
    rememberSaveable(saver = CollapsingHeaderState.Saver) { CollapsingHeaderState() }

/**
 * 上から、戻るボタンの行 [bar]・題名など [heading]・[tabs]・中身を並べる。
 *
 * 中身を下へ送ると、[tabs] だけが残る。少し上へ戻すと [bar] が出て、いちばん上まで戻すと [heading] も出る。
 */
@Composable
fun CollapsingHeader(
    state: CollapsingHeaderState,
    bar: @Composable () -> Unit,
    heading: @Composable () -> Unit,
    tabs: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    /** 今の形。[HeaderShape.Whole] に戻すと、畳む前の位置に戻る */
    shape: () -> HeaderShape = { HeaderShape.Whole },
    /** [heading] の高さが決まった。決まるまでは、後から下へ動かないように、[tabs] と中身を組み立てるだけで見せない */
    isHeadingKnown: Boolean = true,
    content: @Composable () -> Unit,
) {
    // 見出しの上から指を動かしても、畳める
    val drag = Modifier.scrollable(rememberScrollableState { 0f }, Orientation.Vertical)
    val opaque = Modifier.background(OctavoTheme.colors.background)
    // 隠している間は、見えない見出しが指の動きを受け取らないようにする
    val folding = if (shape() == HeaderShape.Whole) Modifier.nestedScroll(state) else Modifier
    // 題名を隠していれば、その高さが後から決まっても、下のものは動かない
    val showsRest = isHeadingKnown || state.isHeadingHidden || shape() != HeaderShape.Whole
    // 置かないだけでは、読み上げの対象に残る
    val rest = if (showsRest) Modifier else Modifier.clearAndSetSemantics {}
    Layout(
        contents =
            listOf(
                { Box(opaque.then(drag)) { heading() } },
                { Box(opaque.then(drag)) { bar() } },
                { Box(rest.then(opaque).then(drag)) { tabs() } },
                { Box(rest) { content() } },
            ),
        modifier = modifier.clipToBounds().then(folding),
    ) { (headings, bars, tabRows, contents), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val headingPlaced = headings.single().measure(loose)
        val barPlaced = bars.single().measure(loose)
        val tabsPlaced = tabRows.single().measure(loose)
        state.measured(barPlaced.height, headingPlaced.height)
        // 中身が形を変えたコマで見出しも動くように、組み立てるときではなく、置くときに読む
        val current = shape()
        val tabsTop =
            when (current) {
                HeaderShape.Whole -> state.headingTop + headingPlaced.height
                HeaderShape.Bar -> barPlaced.height
                HeaderShape.Tabs, HeaderShape.Hidden -> 0
            }
        val contentTop = if (current == HeaderShape.Hidden) 0 else tabsTop + tabsPlaced.height
        val height = (constraints.maxHeight - contentTop).coerceAtLeast(0)
        val contentPlaced = contents.single().measure(constraints.copy(minHeight = height, maxHeight = height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            if (showsRest) contentPlaced.place(0, contentTop)
            if (current == HeaderShape.Whole) {
                headingPlaced.place(0, state.headingTop)
                barPlaced.place(0, state.barTop)
            }
            if (current == HeaderShape.Bar) barPlaced.place(0, 0)
            if (showsRest && current != HeaderShape.Hidden) tabsPlaced.place(0, tabsTop)
        }
    }
}
