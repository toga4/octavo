package dev.clomie.octavo.core.design

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

/** 画面の中を探す欄。[hint] は、何を探すかを伝える。右端のボタンのほか、「戻る」の操作でも閉じる */
@Composable
fun SearchBar(
    word: String,
    hint: String,
    onChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val field = rememberTextFieldState(word)
    val currentOnChange by rememberUpdatedState(onChange)
    val text = field.text.toString()
    LaunchedEffect(text) { currentOnChange(text) }
    val focus = remember { FocusRequester() }
    // 探して見つけたものを開き、戻ってきたときは、キーボードで一覧を隠さない
    LaunchedEffect(Unit) { if (field.text.isEmpty()) focus.requestFocus() }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = onClose)
    Row(modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        SearchField(field, hint, Modifier.weight(1f).padding(start = 12.dp).focusRequester(focus))
        GlyphButton(Glyph.Close, "Close search", onClose)
    }
}
