package dev.clomie.octavo.feature.diff

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import dev.clomie.octavo.core.design.ScreenNavDisplay
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.github.PullRequestRef
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable

/** 差分に重ねて開く画面 */
enum class DiffPanel { Files, Notes }

/** [range] の差分から開いたパネル。[range] が null なら、PR のすべての変更か、PR の外の差分から開いた */
@Serializable
internal data class OpenedPanel(
    val panel: DiffPanel,
    val range: CommitRange?,
)

/** 差分に重ねて開いているパネル。見出しごと覆うため、差分の画面の外で持つ */
@Stable
class DiffPanelState internal constructor(
    opened: MutableState<OpenedPanel?>,
    private val trees: SaveableStateHolder,
) {
    internal var opened by opened
        private set

    internal fun open(
        panel: DiffPanel,
        range: CommitRange? = null,
    ) {
        opened = OpenedPanel(panel, range)
    }

    internal fun close() {
        opened = null
    }

    /** [range] の差分のファイルの一覧。閉じて開き直しても、見ていた位置と閉じたディレクトリを保つ */
    @Composable
    internal fun Files(
        range: CommitRange?,
        state: DiffUiState,
        onPerform: (DiffAction) -> Unit,
    ) = trees.SaveableStateProvider("$range") {
        DiffFilesPanel(
            state = state,
            treeState = rememberFileTreeState(),
            onSelect = {
                onPerform(DiffAction.Show(DiffPosition(it)))
                close()
            },
            onToggleView = { onPerform(DiffAction.ToggleViewed(it)) },
            onShowTree = { onPerform(DiffAction.ShowFileTree(it)) },
            onClose = ::close,
        )
    }
}

@Composable
fun rememberDiffPanelState(): DiffPanelState {
    val opened =
        rememberSerializable(stateSerializer = OpenedPanel.serializer().nullable) { mutableStateOf<OpenedPanel?>(null) }
    val trees = rememberSaveableStateHolder()
    return remember(opened, trees) { DiffPanelState(opened, trees) }
}

/** PR の画面 [content] に、差分のタブから開いたパネルを重ねる */
@Composable
fun DiffPanels(
    state: DiffPanelState,
    pull: PullRequestRef,
    viewModelOf: @Composable (DiffSubject) -> DiffViewModel,
    onCopy: (String) -> Unit,
    content: @Composable () -> Unit,
) = DiffLayers(
    state,
    panel = { opened ->
        val viewModel = viewModelOf(opened.range.subjectIn(pull))
        val diff by viewModel.state.collectAsStateWithLifecycle()
        PanelContent(opened, state, pull, diff, viewModel::perform, onCopy)
    },
    content = content,
)

/** [diff] から [opened] で開いたパネル */
@Composable
internal fun PanelContent(
    opened: OpenedPanel,
    state: DiffPanelState,
    pull: PullRequestRef,
    diff: DiffUiState,
    onPerform: (DiffAction) -> Unit,
    onCopy: (String) -> Unit,
) = when (opened.panel) {
    DiffPanel.Files -> state.Files(opened.range, diff, onPerform)
    DiffPanel.Notes -> NotesPanel(pull.number, diff.orderedNotes, diff.failures, onPerform, onCopy, state::close)
}

/** [content] に、開いているパネルを重ねる。パネルは画面の遷移と同じ動きで開閉し、「戻る」の操作でも閉じる */
@Composable
internal fun DiffLayers(
    state: DiffPanelState,
    panel: @Composable (OpenedPanel) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val opened = state.opened
    val layers = remember(opened) { listOfNotNull(DiffLayer.Lines, opened?.let(DiffLayer::Panel)) }
    ScreenNavDisplay(
        layers,
        onBack = state::close,
        modifier,
        // パネルを閉じたときに、見ていた位置を保つ
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
    ) { layer ->
        when (layer) {
            DiffLayer.Lines -> content()
            is DiffLayer.Panel -> panel(layer.opened)
        }
    }
}

/** 重ねる画面の並び。先頭は差分で、パネルを開くと、その上に重なる */
private sealed interface DiffLayer {
    data object Lines : DiffLayer

    data class Panel(
        val opened: OpenedPanel,
    ) : DiffLayer
}
