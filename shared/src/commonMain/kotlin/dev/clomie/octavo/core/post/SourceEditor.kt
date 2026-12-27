package dev.clomie.octavo.core.post

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.PillButton
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.centerField
import dev.clomie.octavo.core.editor.EditorHeader
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.editor.FieldShape
import dev.clomie.octavo.core.github.EditableBody
import dev.clomie.octavo.core.github.SourceText
import dev.clomie.octavo.core.mention.Person

/**
 * GitHub にある題名と本文を書き換える。[writing] が [Writing.Draft] で残す範囲の中に置く。
 *
 * [opened] は、初めて開いたときの文である。書きかけのまま閉じて開き直すと、残した文と、それを書き始めたときの文を使う。
 */
@Composable
fun SourceEditor(
    body: EditableBody,
    opened: OpenedSource?,
    writing: Writing,
    size: EditorSize,
    canSave: Boolean,
    onPerform: (SourceAction) -> Unit,
    people: List<Person>,
    onFindPeople: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val base =
        rememberSaveable(saver = SourceSaver) { opened?.takeIf { it.body == body }?.text ?: SourceText(null, "") }
    val title = rememberTextFieldState(base.title.orEmpty())
    // 題名のある長い文は初めから、コメントは終わりから書く
    val cursor = if (base.title == null) base.body.length else 0
    val draft = rememberTextFieldState(base.body, TextRange(cursor))
    val text = SourceText(base.title?.let { title.text.trim().toString() }, draft.text.toString())
    val discard = {
        writing.finish(Recipient.Source(body))
        onPerform(SourceAction.Close)
    }
    WritingPanel(
        draft = draft,
        header = { EditorHeader("Edit", size, discard, glyph = Glyph.Edit) },
        size = size,
        onBack = {
            if (text == base) {
                discard()
            } else {
                writing.stop()
                onPerform(SourceAction.Close)
            }
        },
        people = people,
        onFindPeople = onFindPeople,
        button = {
            PillButton(
                onClick = { onPerform(SourceAction.Save(body, base, text)) },
                enabled = canSave && text != base && (text.title ?: text.body).isNotBlank(),
                minHeight = 34.dp,
            ) { GlyphIcon(Glyph.Check, "Save", size = 17.dp, strokeWidth = 2.6f) }
        },
        modifier = modifier,
        label = if (base.title == null) "Comment" else "Description",
    ) { if (base.title != null) TitleField(title) }
}

/** 本文の上に置く、題名の欄 */
@Composable
internal fun TitleField(
    title: TextFieldState,
    modifier: Modifier = Modifier,
) {
    val colors = OctavoTheme.colors
    BasicTextField(
        state = title,
        inputTransformation = OneLine,
        textStyle = OctavoTheme.type.item.copy(color = colors.text),
        cursorBrush = SolidColor(colors.mark),
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(end = 10.dp, bottom = 8.dp)
                .semantics { contentDescription = "Title" },
        decorator = { field ->
            Box(
                Modifier
                    .background(colors.background, FieldShape)
                    .border(1.dp, colors.line, FieldShape)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                if (title.text.isEmpty()) Text("Title", style = OctavoTheme.type.item, color = colors.subtle)
                Box(Modifier.centerField(OctavoTheme.type.item)) { field() }
            }
        },
    )
}

/** 題名に改行を入れさせない */
private val OneLine =
    InputTransformation {
        for (index in 0 until length) {
            if (charAt(index) == '\n') replace(index, index + 1, " ")
        }
    }

private val SourceSaver =
    listSaver<SourceText, String?>(
        save = { listOf(it.title, it.body) },
        restore = { (title, body) -> SourceText(title, body.orEmpty()) },
    )
