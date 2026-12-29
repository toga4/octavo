package dev.clomie.octavo.feature.newpull

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.code.BranchName
import dev.clomie.octavo.core.code.BranchRow
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.code.RefLabel
import dev.clomie.octavo.core.design.ChoicePills
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.MenuMark
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.Segment
import dev.clomie.octavo.core.design.SegmentedChoice
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.design.glyph
import dev.clomie.octavo.core.editor.EditorHeader
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.github.PullState
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.Pick
import dev.clomie.octavo.core.pick.PickMenu
import dev.clomie.octavo.core.post.NewItemActions
import dev.clomie.octavo.core.post.NewItemEditor
import dev.clomie.octavo.core.post.NewItemLayout
import dev.clomie.octavo.core.post.NewItemText
import dev.clomie.octavo.core.text.countText

/** 2 つのブランチの変更 [changes] の上に、新しい PR を書く欄を置く */
@Composable
fun NewPullRoute(
    viewModel: NewPullViewModel,
    onClose: () -> Unit,
    /** 作り終えた PR を、この画面の代わりに開く */
    onCreate: (PullRequestRef) -> Unit,
    /** 同じブランチの PR を開く */
    onOpenPull: (PullRequestRef) -> Unit,
    modifier: Modifier = Modifier,
    changes: @Composable (base: String, head: String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NewItemLayout(
        state.created,
        isWriting = true,
        onWrite = {},
        onOpen = {
            viewModel.perform(NewPullAction.Opened)
            onCreate(it)
        },
        editor = { size, inner -> NewPullEditor(state, size, viewModel::perform, onClose, onOpenPull, inner) },
        modifier,
    ) {
        val base = state.base
        val head = state.draft.head
        if (base != null && head != null) changes(base, head)
    }
}

/** 新しい PR のブランチを選び、題名と本文を書く */
@Composable
internal fun NewPullEditor(
    state: NewPullUiState,
    size: EditorSize,
    onPerform: (NewPullAction) -> Unit,
    onClose: () -> Unit,
    onOpenPull: (PullRequestRef) -> Unit,
    modifier: Modifier = Modifier,
) = NewItemEditor(
    NewItemText(state.title, state.body, state.replaceCount),
    size,
    NewItemActions(
        onOpen = { onPerform(NewPullAction.Load) },
        onWrite = { title, body -> onPerform(NewPullAction.Write(title, body)) },
        onFindPeople = { onPerform(NewPullAction.FindPeople(it)) },
        onCreate = { title, body -> onPerform(NewPullAction.Create(title, body)) },
        onClose = onClose,
    ),
    createLabel = if (state.isDraft) "Create draft pull request" else "Create pull request",
    state.canCreate,
    state.people,
    state.progress.error,
    onRetry = ({ onPerform(NewPullAction.Load) }).takeIf { state.comparison == null },
    header = { Header(state, size, onClose) },
    modifier,
) {
    Column(Modifier.padding(end = 10.dp)) {
        Branches(state, onPerform)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
            ComparisonNote(state.comparison, onOpenPull, Modifier.weight(1f))
            SegmentedChoice(
                listOf(PullState.Open, PullState.Draft).map { Segment(it, it.name, it.glyph) },
                if (state.isDraft) PullState.Draft else PullState.Open,
                onSelect = { onPerform(NewPullAction.SetDraft(it == PullState.Draft)) },
            )
        }
        TemplatePills(state, onPerform)
    }
}

@Composable
private fun Header(
    state: NewPullUiState,
    size: EditorSize,
    onClose: () -> Unit,
) = EditorHeader(size, onClose, closeLabel = "Close") {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
    ) {
        Text("New pull request", style = OctavoTheme.type.label, maxLines = 1)
        Text(
            "${state.draft.repository}",
            style = OctavoTheme.type.meta,
            color = OctavoTheme.colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
    }
}

/** 取り込む先と、取り込んでもらうブランチ。長い名前どうしは、残りの幅を分け合って末尾を省く */
@Composable
private fun Branches(
    state: NewPullUiState,
    onPerform: (NewPullAction) -> Unit,
) = BranchRow {
    BranchButton(
        state.base,
        "Change base branch",
        state.baseChoices,
        onFind = { onPerform(NewPullAction.FindBases(it)) },
        onPick = { onPerform(NewPullAction.PickBase(it)) },
        Modifier.weight(1f, fill = false),
    )
    GlyphIcon(Glyph.Into, "from", size = 13.dp, tint = OctavoTheme.colors.subtle, strokeWidth = 2.4f)
    BranchButton(
        state.draft.head,
        "Change head branch",
        state.headChoices,
        onFind = { onPerform(NewPullAction.FindHeads(it)) },
        onPick = { onPerform(NewPullAction.PickHead(it)) },
        Modifier.weight(1f, fill = false),
    )
}

/** 選んでいるブランチ。押すと、選び直す一覧を開く */
@Composable
private fun BranchButton(
    /** 選ぶまでは null */
    name: String?,
    description: String,
    choices: Choices<RefChoice>,
    onFind: (String) -> Unit,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    val color = if (name == null) OctavoTheme.colors.subtle else OctavoTheme.colors.accent
    Box(modifier) {
        BranchName(
            name ?: FIND_BRANCH,
            color,
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClickLabel = description, role = Role.DropdownList) { isOpen = true }
                .heightIn(min = 30.dp),
        ) { MenuMark(tint = color) }
        PickMenu(
            isOpen,
            Pick(
                picked = listOfNotNull(name?.let { RefChoice(it, isTag = false) }),
                choices,
                onFind,
                onPick = {
                    isOpen = false
                    onPick(it.name)
                },
            ),
            hint = FIND_BRANCH,
            width = 288.dp,
            onClose = { isOpen = false },
        ) { RefLabel(it, Modifier.weight(1f)) }
    }
}

/** 取り込むコミットの数か、PR を作れない理由 */
@Composable
private fun ComparisonNote(
    comparison: BranchComparison?,
    onOpenPull: (PullRequestRef) -> Unit,
    modifier: Modifier = Modifier,
) = Box(modifier) {
    val pull = comparison?.pull
    when {
        comparison == null -> {}

        pull != null -> {
            Text(
                "View pull request #${pull.number}",
                style = OctavoTheme.type.label,
                color = OctavoTheme.colors.accent,
                modifier = Modifier.clickable(role = Role.Button) { onOpenPull(pull) }.padding(vertical = 6.dp),
            )
        }

        else -> {
            val count = countText(comparison.commits, "commit")
            Text(
                if (comparison.canCreate) count else "There isn't anything to compare",
                style = OctavoTheme.type.meta,
                color = OctavoTheme.colors.subtle,
            )
        }
    }
}

/** 初めから使う雛形のほかにもあれば、選べるようにする。選ぶと、本文を雛形に入れ替える */
@Composable
private fun TemplatePills(
    state: NewPullUiState,
    onPerform: (NewPullAction) -> Unit,
) {
    val templates = state.target?.templates.orEmpty()
    if (templates.all { it.isDefault }) return
    ChoicePills(
        templates,
        label = { it.name.substringBeforeLast('.') },
        isSelected = { it == state.template },
        onSelect = { onPerform(NewPullAction.PickTemplate(it)) },
        Modifier.padding(bottom = 8.dp),
    )
}

private const val FIND_BRANCH = "Find a branch"
