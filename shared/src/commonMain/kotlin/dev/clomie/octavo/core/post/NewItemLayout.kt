package dev.clomie.octavo.core.post

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.editor.rememberEditorSize

/**
 * Issue か Discussion の [list] の下に、新しく書く欄 [editor] を置く。欄を広げている間は、一覧を隠す。
 *
 * [created] は、作り終えたものである。欄を閉じて [onOpen] を呼ぶ。
 */
@Composable
internal fun <T : Any> NewItemLayout(
    created: T?,
    /** 新しく書いている */
    isWriting: Boolean,
    onWrite: (Boolean) -> Unit,
    onOpen: (T) -> Unit,
    editor: @Composable (EditorSize, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    list: @Composable () -> Unit,
) {
    // 長い文を書けるように、初めから広げる
    val editorSize = if (isWriting) rememberEditorSize(isExpanded = true) else null
    // 入力欄を広げている間は一覧を隠し、戻したときに見ていた位置を保つ
    val holder = rememberSaveableStateHolder()
    // 送っている間に入力欄を閉じても、作り終えたら開く
    val currentOnCreate by rememberUpdatedState { item: T ->
        onWrite(false)
        onOpen(item)
    }
    LaunchedEffect(created) { if (created != null) currentOnCreate(created) }
    Column(modifier) {
        if (editorSize?.isExpanded != true) {
            holder.SaveableStateProvider("list") { Box(Modifier.weight(1f)) { list() } }
        }
        if (editorSize != null) {
            val sides = if (editorSize.isExpanded) WindowInsetsSides.Top + Horizontal else Horizontal
            editor(editorSize, Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(sides)))
        }
    }
}

private val Horizontal = WindowInsetsSides.Horizontal
