package dev.clomie.octavo.feature.releaseeditor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.code.BranchName
import dev.clomie.octavo.core.code.RefButton
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.code.RefLabel
import dev.clomie.octavo.core.design.ChoicePill
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Segment
import dev.clomie.octavo.core.design.SegmentedChoice
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.editor.EditorHeader
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.post.NewItemActions
import dev.clomie.octavo.core.post.NewItemEditor
import dev.clomie.octavo.core.post.NewItemLayout
import dev.clomie.octavo.core.post.NewItemText

/** 前の版からの変更 [changes] の上に、Release を書く欄を置く */
@Composable
fun ReleaseEditorRoute(
    viewModel: ReleaseEditorViewModel,
    onClose: () -> Unit,
    /** 送り終えた Release を、この画面の代わりに開く。下書きなら null */
    onSave: (ReleaseRef?) -> Unit,
    modifier: Modifier = Modifier,
    changes: @Composable (previous: String, head: String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NewItemLayout(
        state.saved,
        isWriting = true,
        onWrite = {},
        onOpen = {
            viewModel.perform(ReleaseEditorAction.Opened)
            onSave(it.published)
        },
        editor = { size, inner -> ReleaseEditor(state, size, viewModel::perform, onClose, inner) },
        modifier,
    ) {
        val previous = state.previous
        val head = state.head
        if (previous != null && head != null) changes(previous, head)
    }
}

/** Release のタグ・種類・題名・本文を書く */
@Composable
internal fun ReleaseEditor(
    state: ReleaseEditorUiState,
    size: EditorSize,
    onPerform: (ReleaseEditorAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPublishing = !state.isPublished && !state.staysDraft
    NewItemEditor(
        NewItemText(state.text.title, state.text.body, state.replaceCount),
        size,
        NewItemActions(
            onOpen = { onPerform(ReleaseEditorAction.Load) },
            onWrite = { title, body -> onPerform(ReleaseEditorAction.Write(title, body)) },
            onFindPeople = { onPerform(ReleaseEditorAction.FindPeople(it)) },
            onCreate = { title, body -> onPerform(ReleaseEditorAction.Save(title, body)) },
            onClose = onClose,
        ),
        createLabel =
            when {
                state.isPublished -> "Update release"
                state.staysDraft -> "Save draft"
                else -> "Publish release"
            },
        state.canSave,
        state.people,
        state.progress.error,
        onRetry = ({ onPerform(ReleaseEditorAction.Load) }).takeIf { !state.isLoaded },
        header = {
            Header(state, size) {
                // GitHub にあるものは、書きかけを捨てないと、元の内容から書き直せない
                if (state.id != null) onPerform(ReleaseEditorAction.Discard)
                onClose()
            }
        },
        modifier,
        confirmation = "Watchers get a notification, and workflows may start.".takeIf { isPublishing },
    ) {
        Column(Modifier.padding(end = 10.dp)) {
            Refs(state, onPerform)
            Kinds(state, onPerform)
        }
    }
}

@Composable
private fun Header(
    state: ReleaseEditorUiState,
    size: EditorSize,
    onClose: () -> Unit,
) = EditorHeader(size, onClose, closeLabel = if (state.id == null) "Close" else "Discard changes") {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
    ) {
        Text(if (state.id == null) "New release" else "Edit release", style = OctavoTheme.type.label, maxLines = 1)
        Text(
            "${state.repository}",
            style = OctavoTheme.type.meta,
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
    }
}

/** タグと、新しいタグを付けるブランチ。右に、本文を GitHub に書いてもらうボタンを置き、名前が長ければ次の行に送る */
@Composable
private fun Refs(
    state: ReleaseEditorUiState,
    onPerform: (ReleaseEditorAction) -> Unit,
) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(top = 2.dp, bottom = 7.dp),
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        TagButton(state, onPerform, Modifier.weight(1f, fill = false))
        if (state.newTagTarget != null) {
            GlyphIcon(Glyph.Into, "on", size = 13.dp, tint = OctavoTheme.colors.subtle, strokeWidth = 2.4f)
            TargetButton(state, onPerform, Modifier.weight(1f, fill = false))
        }
    }
    if (state.isLoaded && state.text.tag.isNotEmpty()) {
        Text(
            "Generate release notes",
            style = OctavoTheme.type.label,
            color = OctavoTheme.colors.accent,
            maxLines = 1,
            modifier =
                Modifier
                    .clickable(enabled = !state.progress.isChanging, role = Role.Button) {
                        onPerform(ReleaseTagAction.WriteNotes)
                    }.padding(vertical = 6.dp),
        )
    }
}

@Composable
private fun TargetButton(
    state: ReleaseEditorUiState,
    onPerform: (ReleaseEditorAction) -> Unit,
    modifier: Modifier = Modifier,
) = RefButton(
    state.newTagTarget,
    hint = "Find a branch",
    description = "Change target branch",
    Pick(
        listOfNotNull(state.newTagTarget?.let { RefChoice(it, isTag = false) }),
        state.targetChoices,
        onFind = { onPerform(ReleaseTagAction.FindTargets(it)) },
        onPick = { onPerform(ReleaseTagAction.PickTarget(it.name)) },
    ),
    modifier,
) { RefLabel(it, Modifier.weight(1f)) }

@Composable
private fun TagButton(
    state: ReleaseEditorUiState,
    onPerform: (ReleaseEditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tag = state.text.tag
    if (!state.canPickTag) {
        BranchName(tag, OctavoTheme.colors.text, modifier.heightIn(min = 30.dp))
        return
    }
    RefButton(
        tag.ifEmpty { null },
        hint = "Choose a tag",
        description = "Change tag",
        Pick(
            listOfNotNull(TagChoice(tag, isNew = !state.hasTag).takeIf { tag.isNotEmpty() }),
            state.tagChoices,
            onFind = { onPerform(ReleaseTagAction.FindTags(it)) },
            onPick = { onPerform(ReleaseTagAction.PickTag(it)) },
        ),
        modifier,
    ) { TagLabel(it) }
}

@Composable
private fun RowScope.TagLabel(tag: TagChoice) =
    if (tag.isNew) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            GlyphIcon(Glyph.Tag, null, size = 14.dp, tint = OctavoTheme.colors.subtle)
            Text(
                "Create new tag: ${tag.name}",
                style = OctavoTheme.type.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        RefLabel(RefChoice(tag.name, isTag = true), Modifier.weight(1f))
    }

/** 最新版か試しの版か、公開するか。幅が足りなければ折り返す */
@Composable
private fun Kinds(
    state: ReleaseEditorUiState,
    onPerform: (ReleaseEditorAction) -> Unit,
) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(7.dp),
    verticalArrangement = Arrangement.spacedBy(7.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.padding(bottom = 8.dp),
) {
    Row(Modifier.selectableGroup(), Arrangement.spacedBy(7.dp)) {
        LabelPill("Latest", ReleaseLabel.Latest, state, onPerform)
        LabelPill("Pre-release", ReleaseLabel.Prerelease, state, onPerform)
    }
    if (state.original != null && !state.isPublished) {
        SegmentedChoice(
            listOf(Segment(false, "Publish", Glyph.Tag), Segment(true, "Draft", Glyph.Edit)),
            state.staysDraft,
            onSelect = { onPerform(ReleaseEditorAction.SetDraft(it)) },
        )
    }
}

/** どちらの印も付けないときは、選んでいるものをもう一度押して外す */
@Composable
private fun LabelPill(
    name: String,
    label: ReleaseLabel,
    state: ReleaseEditorUiState,
    onPerform: (ReleaseEditorAction) -> Unit,
) {
    val isSelected = state.original != null && state.text.label == label
    ChoicePill(
        name,
        isSelected,
        onSelect = { onPerform(ReleaseTagAction.SetLabel(if (isSelected) ReleaseLabel.None else label)) },
    )
}
