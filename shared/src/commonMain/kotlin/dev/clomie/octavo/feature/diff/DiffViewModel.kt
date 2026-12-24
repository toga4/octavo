package dev.clomie.octavo.feature.diff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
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
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DiffUiState(ref, settings.state.value))
    val state: StateFlow<DiffUiState> = mutableState.asStateFlow()

    private var headCommit = ""
    private var builders = emptyMap<String, DiffRows>()
    private val contents = mutableMapOf<String, DiffContent>()
    private val revealed = mutableMapOf<String, Map<Int, Revealed>>()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    init {
        viewModelScope.launch {
            settings.state.collect { display -> mutableState.update { it.copy(display = display) } }
        }
        load()
    }

    fun perform(action: DiffAction) =
        when (action) {
            DiffAction.Load -> load()
            is DiffAction.ToggleKind -> toggleKind(action.kind)
            is DiffAction.ToggleFile -> updateFile(action.path) { it.copy(isOpen = !it.isOpen) }
            is DiffAction.Reveal -> reveal(action.path, action.gap)
            is DiffAction.SetCodeSize -> setCodeSize(action.size)
        }

    private fun load() =
        tasks.load(isShown = true) {
            val diff = api.load(ref)
            val files =
                withContext(computation) {
                    builders = diff.files.associate { it.path to DiffRows(it) }
                    diff.files.map { DiffFileState(it, builders.getValue(it.path).build()) }
                }
            headCommit = diff.headCommit
            contents.clear()
            revealed.clear()
            mutableState.update {
                it.copy(
                    title = diff.title,
                    files = files,
                    omittedFiles = diff.omittedFiles,
                    openKinds = initialKinds(diff.files),
                )
            }
        }

    /** 種類ごとに分けて折りたたむが、初めの種類は開いておく */
    private fun initialKinds(files: List<DiffFile>): Set<FileKind> =
        setOfNotNull(FileKind.entries.firstOrNull { kind -> files.any { it.kind == kind } })

    private fun toggleKind(kind: FileKind) {
        mutableState.update {
            it.copy(openKinds = if (kind in it.openKinds) it.openKinds - kind else it.openKinds + kind)
        }
    }

    /** 省いた行を開く。変更後のファイルを、初めて開くときに読む */
    private fun reveal(
        path: String,
        gap: DiffRow.Gap,
    ) {
        if (mutableState.value.files.any { it.file.path == path && it.loadingGap != null }) return
        updateFile(path) { it.copy(loadingGap = gap.index) }
        tasks.runAlongside {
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

    private fun setCodeSize(size: Int) {
        if (settings.state.value.withCodeSize(size) == settings.state.value) return
        tasks.runAlongside { settings.update { it.withCodeSize(size) } }
    }

    private fun updateFile(
        path: String,
        transform: (DiffFileState) -> DiffFileState,
    ) {
        mutableState.update { state ->
            state.copy(files = state.files.map { if (it.file.path == path) transform(it) else it })
        }
    }
}

data class DiffUiState(
    val ref: PullRequestRef,
    val display: DisplaySettings = DisplaySettings(),
    val title: String = "",
    val files: List<DiffFileState> = emptyList(),
    val openKinds: Set<FileKind> = emptySet(),
    val omittedFiles: Int = 0,
    val progress: Progress = Progress(),
)

data class DiffFileState(
    val file: DiffFile,
    val content: DiffRowList,
    val isOpen: Boolean = true,
    /** 読んでいる途中の [DiffRow.Gap] の番号 */
    val loadingGap: Int? = null,
)
