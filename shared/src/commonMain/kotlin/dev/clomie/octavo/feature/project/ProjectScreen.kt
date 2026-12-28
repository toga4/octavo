package dev.clomie.octavo.feature.project

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.GlyphIcon
import dev.clomie.octavo.core.design.ListBar
import dev.clomie.octavo.core.design.MenuChoice
import dev.clomie.octavo.core.design.NamedBar
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.ShareButton
import dev.clomie.octavo.core.design.Text
import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.listing.FilterBar
import dev.clomie.octavo.core.listing.MenuFilter
import dev.clomie.octavo.core.platform.SharedLink
import dev.clomie.octavo.core.post.NewItemLayout
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import dev.clomie.octavo.core.project.ProjectField
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun ProjectRoute(
    viewModel: ProjectViewModel,
    newDraftViewModel: NewDraftViewModel,
    onBack: () -> Unit,
    onOpen: (ItemRef) -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val newDraft by newDraftViewModel.state.collectAsStateWithLifecycle()
    var isWriting by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    ProjectScreen(
        state,
        newDraft,
        isWriting,
        viewModel::perform,
        newDraftViewModel::perform,
        onWrite = { isWriting = it },
        onRefresh = { viewModel.refresh(byUser = true) },
        onBack,
        onOpen,
        onShare,
        modifier,
    )
}

/** 1 つの Project。table と roadmap は一覧で、board は 1 列ずつ見せる */
@Composable
fun ProjectScreen(
    state: ProjectUiState,
    newDraft: NewDraftUiState,
    /** 新しい下書きを書いている */
    isWriting: Boolean,
    onPerform: (ProjectAction) -> Unit,
    onPerformNewDraft: (NewDraftAction) -> Unit,
    onWrite: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpen: (ItemRef) -> Unit,
    onShare: (SharedLink) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) = Column(modifier.fillMaxSize().safeDrawingPadding()) {
    val project = state.project
    val title = project?.title.orEmpty()
    val writing = rememberWriting(state.opened, state.sentTo, onFinish = { onPerform(ProjectAction.DraftCleared) })
    val editorSize = writing.rememberSize()
    // 下書きを書き換えている間は一覧を隠し、閉じたら、見ていた列の同じ所に戻す
    val holder = rememberSaveableStateHolder()
    // board で見ている列。下書きを足すと、その列に入れる
    var column by remember { mutableStateOf<Pair<ProjectField, FieldOption>?>(null) }
    NamedBar(title, onBack, note = "#${state.ref.number}") {
        ShareButton(SharedLink(state.ref.url, title), onShare)
    }
    state.progress.error?.let { ErrorRow(it, onRefresh) }
    if (editorSize?.isExpanded != true) {
        holder.SaveableStateProvider("items") {
            NewItemLayout(
                newDraft.created,
                isWriting && project != null && editorSize == null,
                onWrite,
                onOpen = {
                    onPerformNewDraft(NewDraftAction.Added)
                    onPerform(ProjectAction.Add(it, column))
                },
                editor = { size, inner ->
                    NewDraftEditor(newDraft, project?.id.orEmpty(), size, onPerformNewDraft, { onWrite(false) }, inner)
                },
                Modifier.weight(1f),
            ) {
                Column {
                    val view = state.view
                    if (project != null && view != null) {
                        val onAdd = { onWrite(true) }
                        ViewBar(
                            project.views,
                            view,
                            { onPerform(ProjectAction.Show(it)) },
                            onAdd.takeIf { project.canUpdate },
                        )
                        HorizontalDivider(color = OctavoTheme.colors.line)
                    }
                    ProjectItemList(state, onRefresh, onShowColumn = { column = it }, onPerform, onOpen, now)
                }
            }
        }
    }
    if (editorSize != null) DraftEditor(state, writing, editorSize, onPerform)
}

/** view を選ぶボタンと、その view が絞っている条件。下書きを足せない Project では、[onAdd] を null にする */
@Composable
private fun ViewBar(
    views: List<ProjectView>,
    view: ProjectView,
    onShow: (ProjectView) -> Unit,
    onAdd: (() -> Unit)?,
) = ListBar {
    FilterBar {
        MenuFilter(
            view.number,
            default = views.first().number,
            views.map { choice ->
                MenuChoice(choice.number, choice.name) { GlyphIcon(choice.layout.glyph, null, size = 15.dp) }
            },
            name = "View",
            onChange = { number -> onShow(views.first { it.number == number }) },
            defaultLabel = views.first().name,
            description = "Switch view",
        )
        if (view.filter.isNotEmpty()) {
            Text(
                view.filter,
                style = OctavoTheme.type.meta,
                color = OctavoTheme.colors.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 7.dp),
            )
        }
    }
    if (onAdd != null) GlyphButton(Glyph.Add, "New draft", onAdd, strokeWidth = 2.2f)
}

private val ProjectView.Layout.glyph: Glyph
    get() =
        when (this) {
            ProjectView.Layout.Table -> Glyph.Table
            ProjectView.Layout.Board -> Glyph.Columns
            ProjectView.Layout.Roadmap -> Glyph.Clock
        }
