package dev.clomie.octavo.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** 枠で囲んだ、短い文を書く欄。[label] は何を書くかを伝え、[hint] は書く前に薄く見せる文である */
@Composable
fun TextBox(
    state: TextFieldState,
    label: String,
    hint: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    lineLimits: TextFieldLineLimits = TextFieldLineLimits.SingleLine,
    /** キーボードの完了を押したとき。null なら、キーボードを閉じる */
    onDone: (() -> Unit)? = null,
) {
    val colors = OctavoTheme.colors
    BasicTextField(
        state = state,
        textStyle = OctavoTheme.type.body.copy(color = colors.text),
        cursorBrush = SolidColor(colors.mark),
        lineLimits = lineLimits,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onDone?.let { done -> KeyboardActionHandler { done() } },
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label },
        decorator = { field ->
            Box(Modifier.box(), contentAlignment = Alignment.CenterStart) {
                if (state.text.isEmpty()) {
                    Text(hint, style = OctavoTheme.type.body, color = colors.subtle, maxLines = 1)
                }
                Box(Modifier.centerField(OctavoTheme.type.body)) { field() }
            }
        },
    )
}

/** [TextBox] と同じ枠で囲む */
@Composable
fun Modifier.box(): Modifier =
    fillMaxWidth()
        .background(OctavoTheme.colors.background, BoxShape)
        .border(1.dp, OctavoTheme.colors.line, BoxShape)
        .heightIn(min = 40.dp)
        .padding(horizontal = 12.dp, vertical = 8.dp)

/** [TextBox] の枠の形 */
val BoxShape = RoundedCornerShape(8.dp)
