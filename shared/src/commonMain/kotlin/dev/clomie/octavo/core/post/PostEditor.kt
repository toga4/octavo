package dev.clomie.octavo.core.post

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.editor.EditorField
import dev.clomie.octavo.core.editor.EditorHeader
import dev.clomie.octavo.core.editor.EditorPanel
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.editor.FormatBar
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownView
import dev.clomie.octavo.core.mention.ListPlace
import dev.clomie.octavo.core.mention.MentionBox
import dev.clomie.octavo.core.mention.Person

/** GitHub に送る文を書く。[replyTo] は返信する相手のコメントで、PR や Issue 全体へのコメントでは null */
@Composable
fun PostEditor(
    replyTo: Post?,
    size: EditorSize,
    canSend: Boolean,
    onSend: (String) -> Unit,
    onClose: () -> Unit,
    people: List<Person>,
    onFindPeople: (String) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
) {
    val draft = rememberTextFieldState()
    WritingPanel(
        draft = draft,
        header = {
            EditorHeader(
                replyTo?.author?.name ?: "Comment",
                size,
                onClose = {
                    draft.clearText()
                    onClose()
                },
                glyph = if (replyTo == null) Glyph.Talk else Glyph.Reply,
            )
        },
        size = size,
        onBack = onClose,
        people = people,
        onFindPeople = onFindPeople,
        button = {
            PillButton(
                onClick = { onSend(draft.text.toString()) },
                enabled = canSend && draft.text.isNotBlank(),
                minHeight = 34.dp,
            ) { GlyphIcon(Glyph.Send, "Send", size = 17.dp, strokeWidth = 2.2f) }
        },
        modifier = modifier,
    ) { if (size.isExpanded && replyTo != null) RepliedPost(replyTo, actions) }
}

/**
 * GitHub の Markdown を書く枠。[above] を、[header] と欄の間に置く。
 *
 * 開いたときに [focus] に焦点を合わせ、キーボードを出す。初めに書く欄が別にあれば、その欄の [focus] を渡す。
 */
@Composable
internal fun WritingPanel(
    draft: TextFieldState,
    header: @Composable () -> Unit,
    size: EditorSize,
    onBack: () -> Unit,
    people: List<Person>,
    onFindPeople: (String) -> Unit,
    button: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Comment",
    focus: FocusRequester? = null,
    above: @Composable () -> Unit = {},
) {
    val field = remember { FocusRequester() }
    val first = focus ?: field
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(first, keyboard) {
        first.requestFocus()
        keyboard?.show()
    }
    EditorPanel(
        size,
        onBack,
        top = {
            header()
            above()
        },
        field = {
            MentionBox(draft, people, if (size.isExpanded) ListPlace.Inside else ListPlace.Above, onFindPeople) {
                EditorField(draft, field, size, label = label)
            }
        },
        modifier = modifier,
        bar = { FormatBar(draft, Modifier.padding(top = 2.dp), button) },
    )
}

/** 返信する相手の文。欄を広げて会話が見えない間も、何への返信かを見せる */
@Composable
private fun RepliedPost(
    post: Post,
    actions: MarkdownActions,
) {
    val line = OctavoTheme.colors.line
    Box(
        Modifier
            .fillMaxWidth()
            .padding(end = 10.dp, bottom = 8.dp)
            .drawBehind { drawRect(line, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 11.dp)
            .heightIn(max = 120.dp)
            .verticalScroll(rememberScrollState()),
    ) { MarkdownView(post.body, actions) }
}

/**
 * 返した関数を送るときに呼ぶと、送った文が加わった後に、[onArrive] を呼ぶ。
 *
 * [newest] は、いちばん新しい文の ID である。一覧の続きを読んでも変わらない。
 */
@Composable
fun rememberArrival(
    newest: String?,
    onArrive: suspend () -> Unit,
): () -> Unit {
    var isSending by remember { mutableStateOf(false) }
    val currentOnArrive by rememberUpdatedState(onArrive)
    LaunchedEffect(newest) {
        if (!isSending || newest == null) return@LaunchedEffect
        isSending = false
        // Android では、加わった文を一覧に並べる前に、ここへ来ることがある。一覧の長さを使えるように、次に描くときまで待つ
        withFrameNanos {}
        currentOnArrive()
    }
    return { isSending = true }
}
