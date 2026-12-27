package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/** 虫眼鏡を付けた 1 行の検索欄。[hint] は、入力する前に薄く見せる文である */
@Composable
fun SearchField(
    state: TextFieldState,
    hint: String,
    modifier: Modifier = Modifier,
    /** 一覧を絞る欄では、GitHub を探す虫眼鏡と見分けられるように替える */
    glyph: Glyph = Glyph.Search,
    /** キーボードの検索のボタンを押したとき。null なら、キーボードを閉じる */
    onSearch: (() -> Unit)? = null,
    /** 書いた文字の見せ方。色を付けるときに使う */
    look: OutputTransformation? = null,
) {
    val colors = OctavoTheme.colors
    val lineHeight =
        with(LocalDensity.current) {
            OctavoTheme.type.body.lineHeight
                .toDp()
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.heightIn(min = 40.dp),
    ) {
        GlyphIcon(glyph, null, size = 16.dp, tint = colors.subtle)
        BasicTextField(
            state = state,
            textStyle = OctavoTheme.type.body.copy(color = colors.text),
            cursorBrush = SolidColor(colors.mark),
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = if (onSearch == null) KeyboardOptions.Default else SearchKeyboard,
            onKeyboardAction = onSearch?.let { search -> KeyboardActionHandler { search() } },
            outputTransformation = look,
            modifier = Modifier.weight(1f).semantics { contentDescription = hint },
            decorator = { field ->
                // 何も書いていない欄は、書いた欄より高くなり、書いたときに文字が動く。そのため、高さを決めておく
                Box(Modifier.height(lineHeight)) {
                    if (state.text.isEmpty()) Text(hint, style = OctavoTheme.type.body, color = colors.subtle)
                    Box(Modifier.centerField(OctavoTheme.type.body)) { field() }
                }
            },
        )
    }
}

private val SearchKeyboard = KeyboardOptions(imeAction = ImeAction.Search)
