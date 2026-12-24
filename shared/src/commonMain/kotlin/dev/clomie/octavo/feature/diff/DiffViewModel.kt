package dev.clomie.octavo.feature.diff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.NoteAnchor
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.storage.JsonFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DiffViewModel(
    private val ref: PullRequestRef,
    private val api: DiffApi,
    private val settings: JsonFile<DisplaySettings>,
    private val notes: JsonFile<Notes>,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DiffUiState(ref))
    val state: StateFlow<DiffUiState> = mutableState.asStateFlow()
    val displaySettings: StateFlow<DisplaySettings> = settings.state

    private var pullId = ""
    private var headCommit = ""
    private var builders = emptyMap<String, DiffRows>()
    private val contents = mutableMapOf<String, DiffContent>()
    private val revealed = mutableMapOf<String, Map<Int, Revealed>>()

    init {
        viewModelScope.launch {
            notes.state.collect { saved -> mutableState.update { it.copy(notes = saved.of(ref)) } }
        }
        load()
    }

    fun load() {
        mutableState.update { it.copy(isLoading = true, error = null) }
        launchReporting {
            val diff = api.load(ref)
            val files =
                withContext(computation) {
                    builders = diff.files.associate { it.path to DiffRows(it) }
                    diff.files.map {
                        val isViewed = it.path in diff.viewedPaths
                        DiffFileState(it, builders.getValue(it.path).build(), isOpen = !isViewed, isViewed = isViewed)
                    }
                }
            pullId = diff.id
            headCommit = diff.headCommit
            contents.clear()
            revealed.clear()
            mutableState.update {
                it.copy(
                    title = diff.title,
                    files = files,
                    openKinds = initialKinds(diff.files),
                    selection = null,
                )
            }
        }
    }

    /** 種類ごとに分けて折りたたむが、初めの種類は開いておく */
    private fun initialKinds(files: List<DiffFile>): Set<FileKind> =
        setOfNotNull(FileKind.entries.firstOrNull { kind -> files.any { it.kind == kind } })

    fun toggleKind(kind: FileKind) {
        mutableState.update {
            it.copy(openKinds = if (kind in it.openKinds) it.openKinds - kind else it.openKinds + kind)
        }
    }

    fun toggleFile(path: String) = updateFile(path) { it.copy(isOpen = !it.isOpen) }

    /** 差分の画面が [path] の場所へ移れるように、折りたたみを開く */
    fun show(path: String) {
        updateFile(path) { it.copy(isOpen = true) }
        mutableState.update { state ->
            val kind =
                state.files
                    .find { it.file.path == path }
                    ?.file
                    ?.kind ?: return
            state.copy(openKinds = state.openKinds + kind, target = path)
        }
    }

    fun onTargetShown() = mutableState.update { it.copy(target = null) }

    /** 確認済みの印を付け外しする。結果を待たずに見た目を変え、GitHub が受け付けなければ戻す */
    fun toggleViewed(path: String) {
        val isViewed = !(mutableState.value.files.find { it.file.path == path } ?: return).isViewed
        updateFile(path) { it.copy(isViewed = isViewed, isOpen = !isViewed) }
        launchReporting {
            try {
                api.setViewed(pullId, path, isViewed)
            } catch (e: GitHubException) {
                updateFile(path) { it.copy(isViewed = !isViewed, isOpen = isViewed) }
                throw e
            }
        }
    }

    /** 省いた行を開く。変更後のファイルを、初めて開くときに読む */
    fun reveal(
        path: String,
        gap: DiffRow.Gap,
    ) {
        if (mutableState.value.files.any { it.file.path == path && it.loadingGap != null }) return
        updateFile(path) { it.copy(loadingGap = gap.index) }
        launchReporting {
            try {
                val content = contents.getOrPut(path) { readContent(path) }
                val opened = revealed[path].orEmpty()
                val more = opened + (gap.index to (opened[gap.index] ?: Revealed()).more())
                revealed[path] = more
                val rows = withContext(computation) { builders.getValue(path).build(content, more) }
                updateFile(path) { it.copy(content = rows) }
            } finally {
                updateFile(path) { it.copy(loadingGap = null) }
            }
        }
    }

    private suspend fun readContent(path: String): DiffContent {
        val lines = api.lines(ref, headCommit, path)
        return withContext(computation) { DiffContent(path, lines) }
    }

    /** 行を選ぶ。選んだ行の続きなら、範囲を広げる */
    fun selectLine(
        path: String,
        row: DiffRow.Line,
    ) {
        mutableState.update { state ->
            val file = state.files.find { it.file.path == path } ?: return
            state.copy(selection = file.select(row, state.selection))
        }
    }

    fun moveSelection(
        edge: SelectionEdge,
        step: Int,
    ) = mutableState.update { state ->
        val moved = state.selection?.let { state.selectedFile?.move(it, edge, step) }
        state.copy(selection = moved ?: state.selection)
    }

    fun clearSelection() = mutableState.update { it.copy(selection = null) }

    /** 選んだ行にコメントを付けて、端末に保存する */
    fun addNote(text: String) {
        val path = mutableState.value.selection?.path ?: return
        val anchor = mutableState.value.selectionAnchor ?: return
        clearSelection()
        viewModelScope.launch { notes.update { it.add(ref, path, anchor, text.trim()) } }
    }

    /** 渡したコメントに印を付け、まだ渡していないものと見分ける */
    fun handNotes(handed: List<Note>) {
        viewModelScope.launch { notes.update { it.hand(handed.mapTo(mutableSetOf()) { note -> note.id }) } }
    }

    fun removeNote(id: Int) {
        viewModelScope.launch { notes.update { it.remove(id) } }
    }

    fun setCodeSize(size: Int) {
        if (settings.state.value.withCodeSize(size) == settings.state.value) return
        viewModelScope.launch { settings.update { it.withCodeSize(size) } }
    }

    private fun updateFile(
        path: String,
        transform: (DiffFileState) -> DiffFileState,
    ) {
        mutableState.update { state ->
            state.copy(files = state.files.map { if (it.file.path == path) transform(it) else it })
        }
    }

    private fun launchReporting(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: GitHubException) {
                mutableState.update { it.copy(error = e.message) }
            } finally {
                mutableState.update { it.copy(isLoading = false) }
            }
        }
    }
}

data class DiffUiState(
    val ref: PullRequestRef,
    val title: String = "",
    val files: List<DiffFileState> = emptyList(),
    val openKinds: Set<FileKind> = emptySet(),
    val isLoading: Boolean = false,
    val error: String? = null,
    /** 表示する位置を移す先のファイル。移し終えたら null に戻す */
    val target: String? = null,
    val selection: LineSelection? = null,
    /** この PR に書いた、自分のコメント */
    val notes: List<Note> = emptyList(),
) {
    /** 確認済みのファイルの数と、全体の数 */
    val progress: String get() = "${files.count { it.isViewed }}/${files.size}"

    /** ファイルの並びと行の順に並べたコメント */
    val orderedNotes: List<Note>
        get() {
            val positions = files.withIndex().associate { (index, it) -> it.file.path to index }
            return notes.sortedWith(compareBy({ positions[it.path] ?: Int.MAX_VALUE }, { it.path }, { it.start }))
        }

    internal val selectedFile: DiffFileState? get() =
        selection?.let {
            files.find { file -> file.file.path == it.path }
        }

    /** 選んだ行を、コメントの場所に直したもの */
    val selectionAnchor: NoteAnchor? get() = selection?.let { selectedFile?.content?.anchorOf(it) }
}

data class DiffFileState(
    val file: DiffFile,
    val content: DiffRowList,
    val isOpen: Boolean = true,
    val isViewed: Boolean = false,
    /** 読んでいる途中の [DiffRow.Gap] の番号 */
    val loadingGap: Int? = null,
)
