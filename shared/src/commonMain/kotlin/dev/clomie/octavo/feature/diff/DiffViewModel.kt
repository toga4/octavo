package dev.clomie.octavo.feature.diff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.diff.FileKind
import dev.clomie.octavo.core.find.Finder
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class DiffViewModel(
    private val subject: DiffSubject,
    private val api: DiffApi,
    private val settings: JsonFile<DisplaySettings>,
    /** PR の差分でだけ使う */
    noteTools: NoteTools,
    /** 差分を初めて読んだ後にする操作 */
    initialAction: DiffAction? = null,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    val state: StateFlow<DiffUiState>
        field =
        MutableStateFlow(
            DiffUiState(subject, title = api.knownTitle(subject).orEmpty(), display = settings.state.value),
        )

    private var loaded: LoadedDiff? = null

    /** 差分を読む前に頼まれた、読み終えてからする操作 */
    private var awaitedAction = initialAction

    /** 画面の一番上に見えている場所 */
    private var top: RowPlace? = null

    private val finder =
        Finder(
            viewModelScope,
            computation,
            find = { word -> state.value.search(word) },
            current = { state.value.found },
            update = { change -> state.update { it.show(change(it.found)) } },
            firstOf = { hits -> state.value.firstFrom(top, hits) },
        )

    /** 画面に見せた */
    private var isOpened = false

    /** 確認済みの印は 1 つずつ送り、送っている間は差分を読み直さない */
    private val viewedChanges = Mutex()

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    /** コメントは PR 全体の差分での行に付けるため、1 つのコミットの差分では null */
    private val noteTaking =
        (subject as? DiffSubject.Pull)?.let { NoteTaking(it.ref, noteTools, state, tasks, viewModelScope) }

    init {
        viewModelScope.launch {
            settings.state.collect { display -> state.update { it.copy(display = display) } }
        }
        load()
    }

    fun perform(action: DiffAction) {
        when (action) {
            DiffAction.Load -> {
                load()
            }

            is DiffAction.ToggleKind -> {
                state.update { it.toggle(action.kind) }
            }

            is DiffAction.ToggleFile -> {
                updateFile(action.path, DiffFileState::toggleOpen)
            }

            is DiffAction.ToggleViewed -> {
                toggleViewed(action.path)
            }

            is DiffAction.Show, is DiffAction.ShowLinked -> {
                show(action)
            }

            DiffAction.TargetShown -> {
                state.update { it.copy(target = null) }
            }

            is DiffAction.Reveal -> {
                reveal(action.path, action.gap)
            }

            is DiffAction.Find -> {
                finder.perform(action.action)
            }

            is DiffAction.ShowTop -> {
                top = action.place
            }

            is DiffAction.SetCodeSize -> {
                setCodeSize(action.size)
            }

            is DiffAction.ShowTalks -> {
                tasks.runAlongside { settings.update { it.copy(showsTalks = action.isShown) } }
            }

            is DiffAction.ShowFileTree -> {
                tasks.runAlongside {
                    settings.update { it.copy(showsFileTree = action.isShown) }
                }
            }

            is NoteAction -> {
                noteTaking?.perform(action)
            }
        }
    }

    /** 差分を画面に見せる。先に読んだときに失敗していれば、読み直す */
    fun open() {
        isOpened = true
        if (loaded == null) load()
    }

    /** 先に読んだ差分が [latestCommit] より古ければ、読み直す。画面に見せた後は、読んでいる位置が消えるため、読み直さない */
    fun follow(latestCommit: String) {
        if (!isOpened && state.value.isOlderThan(latestCommit)) load()
    }

    private fun load() =
        tasks.load(isShown = true) {
            viewedChanges.withLock {
                val diff =
                    when (subject) {
                        is DiffSubject.Pull -> api.load(subject.ref)
                        is DiffSubject.Commit -> api.load(subject.repository, subject.sha)
                        is DiffSubject.Range -> api.load(subject)
                        is DiffSubject.Comparison -> api.load(subject)
                    }
                val next = withContext(computation) { LoadedDiff(diff) }
                loaded = next
                state.update {
                    it.copy(
                        title = diff.title,
                        isMine = diff.isMine,
                        headCommit = diff.headCommit,
                        baseCommit = diff.baseCommit,
                        base = diff.base,
                        commit = diff.commit,
                        comparison = diff.comparison,
                        files = next.initialFiles,
                        omittedFiles = diff.omittedFiles,
                        isCut = diff.isCut,
                        openKinds = initialKinds(diff.files),
                        selection = null,
                    )
                }
                finder.refresh()
            }
            awaitedAction?.let(::perform)
            awaitedAction = null
        }

    private fun show(action: DiffAction) {
        if (loaded == null) {
            awaitedAction = action
            return
        }
        state.update { state ->
            when (action) {
                is DiffAction.Show -> state.show(action.target)
                is DiffAction.ShowLinked -> state.show(action.anchor)
                else -> state
            }
        }
    }

    /** 確認済みの印を付け外しする。結果を待たずに見た目を変え、GitHub が受け付けなければ、GitHub の状態に戻す */
    private fun toggleViewed(path: String) {
        updateFile(path, DiffFileState::toggleView)
        tasks.runAlongside {
            // 前の送信を待つ間に押し直していれば、最後に選んだ状態だけを送る
            viewedChanges.withLock {
                val diff = loaded ?: return@withLock
                val isViewed = path in diff.viewedPaths
                val wanted = state.value.find(path)?.isViewed == true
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
        if (state.value.find(path)?.loadingGap != null) return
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
                // 開いた行の中も探す
                finder.refresh()
            }
        }
    }

    private suspend fun readContent(
        commit: String,
        path: String,
    ): DiffContent {
        val lines = api.lines(subject.repository, commit, path)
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
        state.update { it.update(path, transform) }
    }
}

/** 種類ごとに分けて折りたたむが、初めの種類は開いておく */
private fun initialKinds(files: List<DiffFile>): Set<FileKind> =
    setOfNotNull(FileKind.entries.firstOrNull { kind -> files.any { it.kind == kind } })
