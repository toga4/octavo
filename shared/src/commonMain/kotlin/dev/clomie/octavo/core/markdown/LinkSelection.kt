package dev.clomie.octavo.core.markdown

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import dev.clomie.octavo.core.code.LocalSelection

/**
 * [spans] のリンクの上を長押ししたときに、リンクの文字を選ぶ。
 *
 * Compose のリンクは、指を置いた時点で操作を受け取る。
 * そのままでは、長押ししても文字を選べず、指を離したときにリンクが開く。
 */
@Composable
internal fun Modifier.selectsPressedLink(
    spans: List<MarkdownSpan>,
    layout: () -> TextLayoutResult?,
): Modifier {
    val selection = LocalSelection.current
    if (selection == null || spans.none { it.style.url != null }) return this
    val haptics = LocalHapticFeedback.current
    val currentLayout by rememberUpdatedState(layout)
    return pointerInput(selection, haptics) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // リンクの外の長押しは、SelectionContainer が受け取る
            if (!down.isConsumed) return@awaitEachGesture
            val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            val shown = currentLayout() ?: return@awaitEachGesture
            val link = shown.linkAt(press.position) ?: return@awaitEachGesture
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            selection.select(shown.layoutInput.text, link)
            consumeUntilUp()
            // SelectionContainer は、つまみを引いていない指が離れると、選択を解除する
            selection.select(shown.layoutInput.text, link)
        }
    }
}

/** 指を離すまでの操作を、リンクより先に受け取り、リンクを開かせない */
private suspend fun AwaitPointerEventScope.consumeUntilUp() {
    do {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        event.changes.forEach { it.consume() }
    } while (event.changes.any { it.pressed })
}

private fun TextLayoutResult.linkAt(position: Offset): TextRange? {
    val caret = getOffsetForPosition(position)
    val text = layoutInput.text
    val link = listOf(caret, caret - 1).firstNotNullOfOrNull { text.getLinkAnnotations(it, it + 1).firstOrNull() }
    return link?.let { TextRange(it.start, it.end) }
}

/**
 * 選べる範囲に並ぶ文のうち、[text] の [range] を選ぶ。
 *
 * [SelectionState.select] は、並んだ文をつないだ位置で範囲を受け取り、文の境目の位置を、前の文の終わりとみなす。
 * 文の初めから選ぶときは、終わりから 2 文字目までを逆向きに選び、残りの 1 文字へ広げる。
 */
private fun SelectionState.select(
    text: AnnotatedString,
    range: TextRange,
) {
    val texts = getSelectableTexts()
    val index = texts.indexOfFirst { it === text }
    if (index < 0) return
    val start = texts.take(index).sumOf { it.length }
    if (range.start == 0 && index > 0 && range.length > 1) {
        select(TextRange(start + range.end, start + 1))
        extendSelectionByWord()
    } else {
        select(TextRange(start + range.start, start + range.end))
    }
}
