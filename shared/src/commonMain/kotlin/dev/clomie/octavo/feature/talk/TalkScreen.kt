package dev.clomie.octavo.feature.talk

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.clomie.octavo.core.design.ErrorRow
import dev.clomie.octavo.core.design.Glyph
import dev.clomie.octavo.core.design.GlyphButton
import dev.clomie.octavo.core.design.OctavoTheme
import dev.clomie.octavo.core.design.RefreshBox
import dev.clomie.octavo.core.design.TabItem
import dev.clomie.octavo.core.design.TabPager
import dev.clomie.octavo.core.design.TabPagerState
import dev.clomie.octavo.core.design.TabStrip
import dev.clomie.octavo.core.design.rememberTabPagerState
import dev.clomie.octavo.core.design.showWholeItem
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.editor.EditorSize
import dev.clomie.octavo.core.markdown.MarkdownActions
import dev.clomie.octavo.core.markdown.MarkdownRenderers
import dev.clomie.octavo.core.post.PostEditor
import dev.clomie.octavo.core.post.Recipient
import dev.clomie.octavo.core.post.SourceEditor
import dev.clomie.octavo.core.post.WriteBar
import dev.clomie.octavo.core.post.Writing
import dev.clomie.octavo.core.post.rememberSize
import dev.clomie.octavo.core.post.rememberWriting
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun TalkRoute(
    viewModel: TalkViewModel,
    onBack: () -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onCopy: (String) -> Unit,
    markdownRenderers: MarkdownRenderers,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh(byUser = false) }
    val actions =
        remember(viewModel, onCopy, markdownRenderers) {
            MarkdownActions(onCopy, onReload = { viewModel.refresh(byUser = false) }, markdownRenderers)
        }
    TalkScreen(
        state = state,
        onRefresh = {
            actions.retry()
            viewModel.refresh(byUser = true)
        },
        onBack = onBack,
        onOpenDiff = onOpenDiff,
        onPerform = viewModel::perform,
        actions = actions,
        modifier = modifier,
    )
}

@Composable
fun TalkScreen(
    state: TalkUiState,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onOpenDiff: (DiffPosition) -> Unit,
    onPerform: (TalkAction) -> Unit,
    actions: MarkdownActions,
    modifier: Modifier = Modifier,
    initialTab: TalkTab = TalkTab.Unresolved,
    now: Instant = Clock.System.now(),
) {
    val tabs = rememberTabPagerState(TalkTab.entries, initialTab)
    // 種類を切り替えて戻ったときに、見ていた位置を保つ
    val listStates = TalkTab.entries.associateWith { rememberLazyListState() }
    val writing = rememberWriting(state.opened, state.sentTo, onFinish = { onPerform(TalkAction.DraftCleared) })
    val to = writing.to
    val editorSize = writing.rememberSize()
    // 入力欄を広げている間は、会話を隠す。見ていた位置は listStates に残る
    val showsTalks = editorSize?.isExpanded != true
    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        if (showsTalks) {
            Header(state, tabs, onBack)
            HorizontalDivider(color = OctavoTheme.colors.line)
        }
        state.progress.error?.let { ErrorRow(it, onRefresh) }
        if (showsTalks) {
            RefreshBox(state.progress.isLoading, onRefresh, Modifier.weight(1f)) {
                TabPager(tabs, Modifier.fillMaxSize()) { tab ->
                    val talks = state.of(tab).orEmpty()
                    val list = listStates.getValue(tab)
                    KeepVisible(list, talks.indexOfFirst { it.isTargetOf(to) })
                    LazyColumn(
                        state = list,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(talks, key = { it.id }) { talk ->
                            TalkItem(talk, onOpenDiff, writing::start, onPerform, actions, now)
                        }
                    }
                }
            }
        }
        Editor(state, writing, editorSize, onPerform, actions)
    }
}

/** 画面の下の、新しいコメントを書き始めるボタンか、開いている入力欄 */
@Composable
private fun Editor(
    state: TalkUiState,
    writing: Writing,
    size: EditorSize?,
    onPerform: (TalkAction) -> Unit,
    actions: MarkdownActions,
) {
    val to = writing.to
    if (to == null || size == null) {
        WriteBar(onClick = { writing.start(Recipient.Whole) })
        return
    }
    val canSend = !state.progress.isChanging
    val onFindPeople = { word: String -> onPerform(TalkAction.FindPeople(word)) }
    writing.Draft(to) {
        when (to) {
            is Recipient.NewPost -> {
                PostEditor(
                    replyTo =
                        state.talks
                            ?.find { it.isTargetOf(to) }
                            ?.posts
                            ?.lastOrNull(),
                    size = size,
                    canSend = canSend,
                    onSend = { onPerform(TalkAction.Send(to, it)) },
                    onClose = writing::stop,
                    people = state.people,
                    onFindPeople = onFindPeople,
                    actions = actions,
                )
            }

            is Recipient.Source -> {
                SourceEditor(
                    body = to.body,
                    opened = state.opened,
                    writing = writing,
                    size = size,
                    canSave = canSend,
                    onPerform = { onPerform(TalkAction.Edit(it)) },
                    people = state.people,
                    onFindPeople = onFindPeople,
                )
            }
        }
    }
}

/** 入力欄やキーボードで一覧が短くなっても、返信か書き換えをする会話 ([index] 番目) が隠れないように送る。無ければ、[index] は負 */
@Composable
private fun KeepVisible(
    list: LazyListState,
    index: Int,
) = LaunchedEffect(list, index) {
    if (index >= 0) snapshotFlow { list.layoutInfo.viewportSize.height }.collect { list.showWholeItem(index) }
}

/** [to] へ書く文が、この会話への返信か、この会話の中のコメントの書き換えか */
private fun Talk.isTargetOf(to: Recipient?) =
    when (to) {
        null, Recipient.Whole -> false
        is Recipient.Thread -> to.id == id
        is Recipient.Source -> posts.any { it.editableBody == to.body }
    }

enum class TalkTab { Unresolved, All }

private fun TalkUiState.of(tab: TalkTab) =
    when (tab) {
        TalkTab.Unresolved -> unresolved
        TalkTab.All -> talks
    }

@Composable
private fun Header(
    state: TalkUiState,
    tabs: TabPagerState<TalkTab>,
    onBack: () -> Unit,
) {
    val colors = OctavoTheme.colors
    val unresolved = state.unresolved?.size
    val tint =
        when (unresolved) {
            null -> colors.subtle
            0 -> colors.added
            else -> colors.removed
        }
    Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(Glyph.Back, "戻る", onBack, glyphSize = 19.dp)
        TabStrip(
            tabs =
                listOf(
                    TabItem(TalkTab.Unresolved, "未解決", unresolved, Glyph.Talk, tint),
                    TabItem(TalkTab.All, "すべて", state.talks?.size, Glyph.Talk, colors.subtle),
                ),
            state = tabs,
            modifier = Modifier.weight(1f),
        )
        Text(
            "${state.ref.repo} #${state.ref.number}",
            style = OctavoTheme.type.meta.copy(fontSize = 12.sp),
            color = colors.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
