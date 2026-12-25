package dev.clomie.octavo.core.post

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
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
        title = replyTo?.author?.name ?: "コメント",
        glyph = if (replyTo == null) Glyph.Talk else Glyph.Reply,
        size = size,
        onBack = onClose,
        onClose = {
            draft.clearText()
            onClose()
        },
        people = people,
        onFindPeople = onFindPeople,
        button = {
            PillButton(
                onClick = { onSend(draft.text.toString()) },
                enabled = canSend && draft.text.isNotBlank(),
                minHeight = 34.dp,
            ) { GlyphIcon(Glyph.Send, "送信", size = 17.dp, strokeWidth = 2.2f) }
        },
        modifier = modifier,
    ) { if (size.isExpanded && replyTo != null) RepliedPost(replyTo, actions) }
}

/** GitHub の Markdown を書く枠。[above] を、欄のすぐ上に置く */
@Composable
internal fun WritingPanel(
    draft: TextFieldState,
    title: String,
    glyph: Glyph,
    size: EditorSize,
    onBack: () -> Unit,
    onClose: () -> Unit,
    people: List<Person>,
    onFindPeople: (String) -> Unit,
    button: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "コメント",
    above: @Composable () -> Unit = {},
) {
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(field, keyboard) {
        field.requestFocus()
        keyboard?.show()
    }
    EditorPanel(
        size,
        onBack,
        top = {
            EditorHeader(title, size, onClose, glyph = glyph)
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

/** PR や Issue 全体へのコメントを書き始める、画面の下のボタン */
@Composable
fun WriteBar(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    Column(modifier) {
        HorizontalDivider(color = colors.line)
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier =
                Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .border(1.dp, colors.line, CircleShape)
                    .clickable(role = Role.Button, onClick = onClick)
                    .heightIn(min = 38.dp)
                    .padding(horizontal = 14.dp),
        ) { Text("コメント", style = OctavoTheme.type.body, color = colors.subtle) }
    }
}
