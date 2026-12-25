package dev.clomie.octavo.feature.diff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.checks.ChecksApi
import dev.clomie.octavo.core.checks.FailureFinder
import dev.clomie.octavo.core.diff.DiffPosition
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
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
    checksApi: ChecksApi,
    private val settings: JsonFile<DisplaySettings>,
    private val notes: JsonFile<Notes>,
    peopleApi: PeopleApi,
    /** 差分を見せるコミット。null なら、PR 全体の差分を見せる */
    private val commit: String? = null,
    /** 差分を初めて読んだときに移る場所 */
    private var initialTarget: DiffPosition? = null,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val mutableState = MutableStateFlow(DiffUiState(ref, commit, settings.state.value))
    val state: StateFlow<DiffUiState> = mutableState.asStateFlow()

    private var loaded: LoadedDiff? = null

    /** 確認済みの印は 1 つずつ送り、送っている間は差分を読み直さない */
    private val viewedChanges = Mutex()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    private val finder =
        PeopleFinder(ref, peopleApi, viewModelScope) { people -> mutableState.update { it.copy(people = people) } }

    private val failures =
        FailureFinder(ref, checksApi, viewModelScope) { found -> mutableState.update { it.copy(failures = found) } }

    init {
        viewModelScope.launch {
            settings.state.collect { display -> mutableState.update { it.copy(display = display) } }
        }
        if (commit == null) {
            viewModelScope.launch {
                notes.state.collect { saved -> mutableState.update { it.copy(notes = saved.of(ref)) } }
            }
        }
        load()
    }

    fun perform(action: DiffAction) =
        when (action) {
            DiffAction.Load -> load()
            is DiffAction.ToggleKind -> mutableState.update { it.toggle(action.kind) }
            is DiffAction.ToggleFile -> updateFile(action.path, DiffFileState::toggleOpen)
            is DiffAction.ToggleViewed -> toggleViewed(action.path)
            is DiffAction.Show -> show(action.target)
            DiffAction.TargetShown -> mutableState.update { it.copy(target = null) }
            is DiffAction.Reveal -> reveal(action.path, action.gap)
            is DiffAction.SetCodeSize -> setCodeSize(action.size)
            is DiffAction.ShowTalks -> tasks.runAlongside { settings.update { it.copy(showsTalks = action.isShown) } }
            is NoteAction -> performOnNotes(action)
        }

    private fun performOnNotes(action: NoteAction) {
        when (action) {
            is NoteAction.SelectLine -> mutableState.update { it.select(action.path, action.row) }
            is NoteAction.MoveSelection -> mutableState.update { it.moveSelection(action.edge, action.to) }
            is NoteAction.ClearSelection -> mutableState.update { it.copy(selection = null) }
            is NoteAction.Add -> addNote(action.text)
            is NoteAction.FindPeople -> finder.find(action.word)
            NoteAction.DraftCleared -> mutableState.update { it.copy(isNoteSaved = false) }
            is NoteAction.Remove -> updateNotes { it.remove(action.id) }
            NoteAction.FindFailures -> failures.find()
            is NoteAction.Hand -> updateNotes { it.hand(action.ids) }
        }
    }

    /** 保存できなければ、選んだ行と書きかけの文を残し、保存し直せるようにする */
    private fun addNote(text: String) {
        val state = mutableState.value
        val path = state.selection?.path ?: return
        val anchor = state.selectionAnchor ?: return
        val body = text.trim()
        if (body.isEmpty() || state.isSavingNote) return
        mutableState.update { it.copy(isSavingNote = true) }
        tasks.runAlongside {
            try {
                notes.update { it.add(ref, state.headCommit, path, anchor, body) }
                mutableState.update { it.noteSaved() }
            } finally {
                mutableState.update { it.copy(isSavingNote = false) }
            }
        }
    }

    private fun updateNotes(transform: (Notes) -> Notes) {
        tasks.runAlongside { notes.update(transform) }
    }

    private fun load() =
        tasks.load(isShown = true) {
            viewedChanges.withLock {
                val diff = if (commit == null) api.load(ref) else api.load(ref, commit)
                val next = withContext(computation) { LoadedDiff(diff) }
                loaded = next
                mutableState.update {
                    it.copy(
                        title = diff.title,
                        isMine = diff.isMine,
                        headCommit = diff.headCommit,
                        files = next.initialFiles,
                        omittedFiles = diff.omittedFiles,
                        openKinds = initialKinds(diff.files),
                        selection = null,
                    )
                }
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
        updateFile(path, DiffFileState::toggleView)
        tasks.runAlongside {
            // 前の送信を待つ間に押し直していれば、最後に選んだ状態だけを送る
            viewedChanges.withLock {
                val diff = loaded ?: return@withLock
                val isViewed = path in diff.viewedPaths
                val wanted = mutableState.value.find(path)?.isViewed == true
                if (wanted == isViewed) return@withLock
                try {
                    api.setViewed(diff.id, path, wanted)
                    diff.viewedPaths = if (wanted) diff.viewedPaths + path else diff.viewedPaths - path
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
        val diff = loaded ?: return
        if (mutableState.value.find(path)?.loadingGap != null) return
        updateFile(path) { it.copy(loadingGap = gap.index) }
        tasks.runAlongside {
            var rows: DiffRowList? = null
            try {
                val file = diff.file(path)
                if (file.content == null) file.content = readContent(diff.headCommit, path)
                rows = withContext(computation) { file.reveal(gap.index) }
            } finally {
                // 行を読んでいる間に差分を読み直していれば、前の差分の行を見せない
                if (diff === loaded) updateFile(path) { it.copy(content = rows ?: it.content, loadingGap = null) }
            }
        }
    }

    private suspend fun readContent(
        commit: String,
        path: String,
    ): DiffContent {
        val lines = api.lines(ref, commit, path)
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
        mutableState.update { it.update(path, transform) }
    }
}

/** 種類ごとに分けて折りたたむが、初めの種類は開いておく */
private fun initialKinds(files: List<DiffFile>): Set<FileKind> =
    setOfNotNull(FileKind.entries.firstOrNull { kind -> files.any { it.kind == kind } })
