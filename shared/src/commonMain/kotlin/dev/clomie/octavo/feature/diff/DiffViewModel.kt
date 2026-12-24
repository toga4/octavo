package dev.clomie.octavo.feature.diff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class DiffViewModel(
    private val ref: PullRequestRef,
    private val api: DiffApi,
    private val settings: JsonFile<DisplaySettings>,
    private val notes: JsonFile<Notes>,
    /** 差分を初めて読んだときに移る場所 */
    private var initialTarget: DiffPosition? = null,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DiffUiState(ref, settings.state.value))
    val state: StateFlow<DiffUiState> = mutableState.asStateFlow()

    private var pullId = ""
    private var headCommit = ""
    private var builders = emptyMap<String, DiffRows>()
    private val contents = mutableMapOf<String, DiffContent>()
    private val revealed = mutableMapOf<String, Map<Int, Revealed>>()

    /** GitHub で確認済みになっているファイル */
    private var viewedPaths = emptySet<String>()

    /** 確認済みの印は 1 つずつ送る */
    private val viewedChanges = Mutex()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    init {
        viewModelScope.launch {
            settings.state.collect { display -> mutableState.update { it.copy(display = display) } }
        }
        viewModelScope.launch {
            notes.state.collect { saved -> mutableState.update { it.copy(notes = saved.of(ref)) } }
        }
        load()
    }

    fun perform(action: DiffAction) =
        when (action) {
            DiffAction.Load -> load()
            is DiffAction.ToggleKind -> mutableState.update { it.toggle(action.kind) }
            is DiffAction.ToggleFile -> updateFile(action.path) { it.copy(isOpen = !it.isOpen) }
            is DiffAction.ToggleViewed -> toggleViewed(action.path)
            is DiffAction.Show -> show(action.target)
            DiffAction.TargetShown -> mutableState.update { it.copy(target = null) }
            is DiffAction.Reveal -> reveal(action.path, action.gap)
            is DiffAction.SetCodeSize -> setCodeSize(action.size)
            is NoteAction -> performOnNotes(action)
        }

    private fun performOnNotes(action: NoteAction) {
        when (action) {
            is NoteAction.SelectLine -> mutableState.update { it.select(action.path, action.row) }
            is NoteAction.MoveSelection -> mutableState.update { it.moveSelection(action.edge, action.step) }
            is NoteAction.ClearSelection -> mutableState.update { it.copy(selection = null) }
            is NoteAction.Add -> addNote(action.text)
            is NoteAction.Remove -> updateNotes { it.remove(action.id) }
            is NoteAction.Hand -> updateNotes { it.hand(action.ids) }
        }
    }

    private fun addNote(text: String) {
        val path = mutableState.value.selection?.path ?: return
        val anchor = mutableState.value.selectionAnchor ?: return
        mutableState.update { it.copy(selection = null) }
        updateNotes { it.add(ref, path, anchor, text.trim()) }
    }

    private fun updateNotes(transform: (Notes) -> Notes) {
        tasks.runAlongside { notes.update(transform) }
    }

    private fun load() =
        tasks.load(isShown = true) {
            val diff = api.load(ref)
            val files =
                withContext(computation) {
                    builders = diff.files.associate { it.path to DiffRows(it) }
                    diff.files.map {
                        DiffFileState(it, builders.getValue(it.path).build()).view(it.path in diff.viewedPaths)
                    }
                }
            pullId = diff.id
            viewedPaths = diff.viewedPaths
            headCommit = diff.headCommit
            contents.clear()
            revealed.clear()
            mutableState.update {
                it.copy(
                    title = diff.title,
                    files = files,
                    omittedFiles = diff.omittedFiles,
                    openKinds = initialKinds(diff.files),
                    selection = null,
                )
            }
            initialTarget?.let(::show)
            initialTarget = null
        }

    /** 差分の画面が [target] の場所へ移れるように、折りたたみを開く */
    private fun show(target: DiffPosition) {
        val file = mutableState.value.find(target.path)?.file ?: return
        updateFile(target.path) { it.copy(isOpen = true) }
        mutableState.update { it.copy(openKinds = it.openKinds + file.kind, target = target) }
    }

    /** 確認済みの印を付け外しする。結果を待たずに見た目を変え、GitHub が受け付けなければ、GitHub の状態に戻す */
    private fun toggleViewed(path: String) {
        updateFile(path) { it.view(!it.isViewed) }
        tasks.runAlongside {
            // 前の送信を待つ間に押し直していれば、最後に選んだ状態だけを送る
            viewedChanges.withLock {
                val isViewed = path in viewedPaths
                val wanted = mutableState.value.find(path)?.isViewed == true
                if (wanted == isViewed) return@withLock
                try {
                    api.setViewed(pullId, path, wanted)
                    viewedPaths = if (wanted) viewedPaths + path else viewedPaths - path
                } catch (e: GitHubException) {
                    updateFile(path) { it.view(isViewed) }
                    throw e
                }
            }
        }
    }

    /** 省いた行を開く。変更後のファイルを、初めて開くときに読む */
    private fun reveal(
        path: String,
        gap: DiffRow.Gap,
    ) {
        if (mutableState.value.find(path)?.loadingGap != null) return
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

/** 種類ごとに分けて折りたたむが、初めの種類は開いておく */
private fun initialKinds(files: List<DiffFile>): Set<FileKind> =
    setOfNotNull(FileKind.entries.firstOrNull { kind -> files.any { it.kind == kind } })
