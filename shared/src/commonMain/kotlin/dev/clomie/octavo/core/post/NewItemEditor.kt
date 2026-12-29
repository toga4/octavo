package dev.clomie.octavo.core.post

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.ConfirmMenu
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.mention.Person

/** 書きかけの題名と本文 */
data class NewItemText(
    val title: String,
    val body: String,
    /** 利用者が書いたのではなく、アプリが文を入れ替えた回数。増えたら、入力欄の文を入れ替える */
    val replaceCount: Int,
)

/** 新しい Issue か Discussion を書く操作 */
class NewItemActions(
    /** 入力欄を開いたとき */
    val onOpen: () -> Unit,
    val onWrite: (title: String, body: String) -> Unit,
    val onFindPeople: (word: String) -> Unit,
    val onCreate: (title: String, body: String) -> Unit,
    val onClose: () -> Unit,
)

/** 新しい Issue か Discussion の題名と本文を書く。閉じても、書きかけは端末に残る */
@Composable
internal fun NewItemEditor(
    text: NewItemText,
    size: EditorSize,
    actions: NewItemActions,
    /** 作るボタンの名前 */
    createLabel: String,
    canCreate: Boolean,
    people: List<Person>,
    error: String?,
    /** [error] の後にやり直すこと。null なら、作るボタンをもう一度押す */
    onRetry: (() -> Unit)?,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    /** 作る前に、もう一度押して確かめる文。null なら、すぐに作る */
    confirmation: String? = null,
    /** 題名の上に並べる、雛形かカテゴリの選択肢 */
    choices: @Composable () -> Unit = {},
) {
    val title = rememberTextFieldState(text.title)
    val body = rememberTextFieldState(text.body)
    val focus = remember { FocusRequester() }
    val currentActions by rememberUpdatedState(actions)
    LaunchedEffect(text.replaceCount) {
        title.replaceWith(text.title)
        body.replaceWith(text.body)
    }
    LaunchedEffect(title, body) {
        currentActions.onOpen()
        snapshotFlow { "${title.text}" to "${body.text}" }.collect { (title, body) ->
            currentActions.onWrite(title, body)
        }
    }
    Column(modifier) {
        error?.let { ErrorRow(it, onRetry) }
        WritingPanel(
            draft = body,
            header = header,
            size = size,
            onBack = actions.onClose,
            people = people,
            onFindPeople = actions.onFindPeople,
            button = {
                CreateButton(
                    createLabel,
                    canCreate && title.text.isNotBlank(),
                    confirmation,
                    onCreate = { actions.onCreate("${title.text}", "${body.text}") },
                )
            },
            label = "Description",
            focus = focus,
        ) {
            choices()
            TitleField(title, Modifier.focusRequester(focus))
        }
    }
}

@Composable
private fun CreateButton(
    label: String,
    enabled: Boolean,
    confirmation: String?,
    onCreate: () -> Unit,
) {
    var isAsking by remember { mutableStateOf(false) }
    Box {
        PillButton(
            onClick = { if (confirmation == null) onCreate() else isAsking = true },
            enabled = enabled,
            minHeight = 34.dp,
        ) { GlyphIcon(Glyph.Send, label, size = 17.dp, strokeWidth = 2.2f) }
        if (confirmation != null) {
            ConfirmMenu(isAsking, confirmation, label, Glyph.Send, onClose = { isAsking = false }, onCreate)
        }
    }
}

/** 文が変わるときだけ入れ替える。長い雛形は、初めから読めるようにする */
private fun TextFieldState.replaceWith(text: String) {
    if (this.text.contentEquals(text)) return
    edit {
        replace(0, length, text)
        placeCursorBeforeCharAt(0)
    }
}
