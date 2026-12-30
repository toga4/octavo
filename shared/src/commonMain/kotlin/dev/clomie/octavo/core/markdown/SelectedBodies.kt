package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import dev.clomie.octavo.core.code.hasSelectedText

/** 画面に並ぶ本文の、文字の選択 */
internal class SelectedBodies {
    private val selections = mutableSetOf<SelectionState>()

    /** 文字を選んでいる本文の選択。無ければ null */
    val current: SelectionState? get() = selections.firstOrNull { it.hasSelectedText }

    fun add(selection: SelectionState) {
        val _ = selections.add(selection)
    }

    fun remove(selection: SelectionState) {
        val _ = selections.remove(selection)
    }
}

/** 今いる [ClearsBodySelection] の本文。本文は画面の奥に並ぶため、引数では渡さない */
internal val LocalSelectedBodies = staticCompositionLocalOf<SelectedBodies?> { null }

/**
 * [content] のどこを押しても、本文の選択を解除する。そのタップは、中のものに渡さない。
 *
 * Compose は、選んでいる本文の中を押したときだけ解除する。
 * そのままでは、選択をやめるつもりでほかのコメントを押すと、選択が残り、押した所のチェックボックスやリンクが動く。
 */
@Composable
internal fun ClearsBodySelection(content: @Composable () -> Unit) {
    val bodies = remember { SelectedBodies() }
    CompositionLocalProvider(LocalSelectedBodies provides bodies) {
        Box(
            Modifier.pointerInput(bodies) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
                    val selection = bodies.current ?: return@awaitEachGesture
                    // 長押しは、文字を選び直す操作である
                    val up =
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            waitForUpOrCancellation(PointerEventPass.Initial)
                        } ?: return@awaitEachGesture
                    selection.clear()
                    up.consume()
                }
            },
            propagateMinConstraints = true,
        ) { content() }
    }
}

/** [selection] を、画面のどこを押しても解除できるようにする */
@Composable
internal fun ClearedByTaps(selection: SelectionState) {
    val bodies = LocalSelectedBodies.current ?: return
    DisposableEffect(bodies, selection) {
        bodies.add(selection)
        onDispose { bodies.remove(selection) }
    }
}
