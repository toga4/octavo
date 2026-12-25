package dev.clomie.octavo.core.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.LineDisplayButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.settings.LineDisplay

/**
 * 画面の幅に収まらないことがある [content]。初めは横に送って読み、右上のボタンで折り返す。
 *
 * [content] が折り返さずに収まれば、ボタンを出さない。そのため、折り返さないときの幅を maxIntrinsicWidth で返す。
 * [button] は右上に重ねる。切り替えのボタンを出すときは、[content] をボタンの下にずらす。
 */
@Composable
internal fun WideContent(
    modifier: Modifier = Modifier,
    button: @Composable () -> Unit = {},
    content: @Composable (LineDisplay) -> Unit,
) {
    var display by rememberSaveable { mutableStateOf(LineDisplay.Scroll) }
    val toggle = @Composable {
        LineDisplayButton(
            display,
            onChange = { display = it },
            size = 30.dp,
            glyphSize = 14.dp,
            tint = OctavoTheme.colors.subtle,
        )
    }
    Layout(listOf(toggle, button, { content(display) }), modifier) { (toggles, buttons, contents), constraints ->
        val body = contents.single()
        val overlaid = buttons.map { it.measure(Constraints()) }
        val overlaidWidth = overlaid.sumOf { it.width }
        val isWide = body.maxIntrinsicWidth(Constraints.Infinity) + overlaidWidth > constraints.maxWidth
        val shownToggle = if (isWide) toggles.single().measure(Constraints()) else null
        val top = shownToggle?.height ?: 0
        val placedBody = body.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val width = placedBody.width
        layout(width, maxOf(top + placedBody.height, overlaid.maxOfOrNull { it.height } ?: 0)) {
            placedBody.place(0, top)
            overlaid.forEach { it.place(width - it.width, 0) }
            shownToggle?.place(width - overlaidWidth - shownToggle.width, 0)
        }
    }
}
