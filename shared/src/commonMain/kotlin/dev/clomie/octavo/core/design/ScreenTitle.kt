package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics

/** 1 つのものを見せる画面の題名 */
@Composable
fun ScreenTitle(
    title: String,
    modifier: Modifier = Modifier,
) = Text(title, modifier, style = OctavoTheme.type.title)

/**
 * まだ読んでいない間の中身。分かっている題名だけを、読み終えた後と同じ所に見せる。
 *
 * 読み込みの印は、題名に重ならないように下に置く。[RefreshBox] の印は出さないようにして使う。
 */
@Composable
fun KnownTitle(
    title: String?,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
) {
    if (title == null) return
    Column(modifier) {
        ScreenTitle(title, Modifier.padding(horizontal = ScreenEdge))
        if (isLoading) LoadingRow()
    }
}

/** 高さと幅だけを空け、描かず、操作も読み上げもさせない。後から入る行の場所を取るために、同じ行の見本に付ける */
fun Modifier.reservingSpace(): Modifier =
    clearAndSetSemantics {}.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {}
    }
