package dev.clomie.octavo.core.code

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult

/** コードの名前の印。値は、折り返しで分かれる前の名前 */
private const val NAME = "octavo.name"

/** [range] は [name] を書いた所 */
internal fun AnnotatedString.Builder.markName(
    range: IntRange,
    name: String,
) = addStringAnnotation(NAME, name, range.first, range.last + 1)

/** [index] 文字目にある名前。無ければ null */
internal fun AnnotatedString.nameAt(index: Int): String? =
    getStringAnnotations(NAME, index, index + 1).firstOrNull()?.item

/**
 * コードの名前のタップ。
 *
 * [layout] は、名前に [markName] の印を付けた文字の並び。
 * 名前の外を押したときは何も受け取らず、行のタップ ([tapLine]) に任せる。
 */
@Composable
internal fun Modifier.tapName(
    layout: () -> TextLayoutResult?,
    isSelectingText: () -> Boolean,
    onTap: (String) -> Unit,
): Modifier {
    val currentLayout by rememberUpdatedState(layout)
    val currentIsSelecting by rememberUpdatedState(isSelectingText)
    val currentOnTap by rememberUpdatedState(onTap)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val wasSelecting = currentIsSelecting()
            val up = waitForUpOrCancellation()
            if (up == null || wasSelecting) return@awaitEachGesture
            val name = currentLayout()?.nameAt(up.position) ?: return@awaitEachGesture
            up.consume()
            currentOnTap(name)
        }
    }
}

/** [position] にある名前。指で押しやすいように、前後 1 文字分まで外れていてもよい */
private fun TextLayoutResult.nameAt(position: Offset): String? {
    val text = layoutInput.text
    val caret = getOffsetForPosition(position)
    return listOf(caret, caret - 1)
        .filter { it in text.indices }
        .sortedBy { distance(it, position) }
        .filter { distance(it, position) <= getBoundingBox(it).width }
        .firstNotNullOfOrNull(text::nameAt)
}

/** [index] 文字目から [position] までの、横の距離 */
private fun TextLayoutResult.distance(
    index: Int,
    position: Offset,
): Float {
    val box = getBoundingBox(index)
    return maxOf(box.left - position.x, position.x - box.right, 0f)
}
