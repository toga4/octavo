package dev.clomie.octavo.core.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.BackHandler
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ScreenEdge
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerField

/**
 * 画面の下に置く、文を書く枠。[top]・[field]・[bar] を上から並べる。
 *
 * [top] には [EditorHeader] を、[field] には [EditorField] を置く。
 * 欄を広げても [bar] のボタンが隠れないように、[field] には、ほかの 2 つを置いた残りの高さだけを渡す。
 * 「戻る」の操作では、広げていれば元の大きさに戻し、そうでなければ [onBack] を呼ぶ。
 */
@Composable
fun EditorPanel(
    size: EditorSize,
    onBack: () -> Unit,
    top: @Composable ColumnScope.() -> Unit,
    field: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    bar: @Composable () -> Unit = {},
) {
    BackHandler(onBack = { if (size.isExpanded) size.toggle() else onBack() })
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(OctavoTheme.colors.raised, if (size.isExpanded) RectangleShape else PanelShape)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(start = ScreenEdge, bottom = 12.dp),
    ) {
        top()
        Box(Modifier.weight(1f, fill = false)) { field() }
        bar()
    }
}

/** 文を書く欄。[button] があれば欄の右下に置き、長い文でも文字が隠れないように、文字の下の行に並べる */
@Composable
fun EditorField(
    draft: TextFieldState,
    focus: FocusRequester,
    size: EditorSize,
    modifier: Modifier = Modifier,
    label: String = "Comment",
    button: (@Composable () -> Unit)? = null,
) = FramedField(
    draft,
    focus,
    size,
    OctavoTheme.type.body,
    label,
    modifier,
    rememberLineContinuation(draft),
    button = button,
)

/** コードを書く欄。書いたとおりに残るように、キーボードに文字を直させない */
@Composable
fun CodeField(
    draft: TextFieldState,
    focus: FocusRequester,
    size: EditorSize,
    style: TextStyle,
    modifier: Modifier = Modifier,
) = FramedField(
    draft,
    focus,
    size,
    style,
    label = "Code",
    modifier,
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false),
)

@Composable
private fun FramedField(
    draft: TextFieldState,
    focus: FocusRequester,
    size: EditorSize,
    style: TextStyle,
    label: String,
    modifier: Modifier = Modifier,
    inputTransformation: InputTransformation? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    button: (@Composable () -> Unit)? = null,
) {
    val colors = OctavoTheme.colors
    BasicTextField(
        state = draft,
        inputTransformation = inputTransformation,
        keyboardOptions = keyboardOptions,
        textStyle = style.copy(color = colors.text),
        cursorBrush = SolidColor(colors.mark),
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(end = 10.dp)
                .editorHeight(size)
                .focusRequester(focus)
                .semantics { contentDescription = label },
        decorator = { field ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.background, FieldShape)
                    .border(1.dp, colors.line, FieldShape)
                    .padding(start = 10.dp, top = 7.dp, end = 6.dp, bottom = 6.dp),
            ) {
                Box(Modifier.weight(1f, fill = size.isFixed).padding(end = 4.dp)) {
                    if (draft.text.isEmpty()) {
                        Text(label, style = style, color = colors.subtle)
                    }
                    Box(Modifier.centerField(style)) { field() }
                }
                if (button != null) Box(Modifier.align(Alignment.End)) { button() }
            }
        },
    )
}

private val PanelShape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)

/** 文を書く欄の形 */
internal val FieldShape = RoundedCornerShape(9.dp)
