package dev.clomie.octavo.feature.code

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.code.DocumentApi
import dev.clomie.octavo.core.code.RefApi
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.SharedRead
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** リポジトリのファイルを、フォルダーの木に並べる */
class CodeViewModel(
    private val repository: RepositoryRef,
    private val api: CodeApi,
    private val documentApi: DocumentApi,
    refApi: RefApi,
    /** 初めに見せる場所。null なら、既定のブランチの根 */
    target: CodePlace? = null,
    private val computation: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val mutableState = MutableStateFlow(CodeUiState(revision = target?.revision))
    val state: StateFlow<CodeUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val refs =
        ChoiceFinder(
            viewModelScope,
            search = { word -> refApi.all(repository, word) },
            onShow = { found -> mutableState.update { it.copy(refs = found) } },
        )

    /** 次に読む場所 */
    private var place = target ?: CodePlace(repository)

    /** README まで読み終えたコミット */
    private var loaded: String? = null

    /** 名前で探すための、見ているコミットのすべてのファイル */
    private var files: SharedRead<FileList>? = null
    private var searching: Job? = null

    /** ブランチが進んでいれば読み直す。[byUser] が false のときは、表示中の木を残したまま、進行を見せない */
    fun refresh(byUser: Boolean) {
        if (byUser) mutableState.update { it.copy(folderError = null) }
        tasks.load(isShown = byUser || state.value.commit == null) { reload() }
    }

    fun perform(action: CodeAction) {
        when (action) {
            is CodeAction.Toggle -> toggle(action.folder)
            is CodeAction.FindRefs -> refs.find(action.word)
            is CodeAction.SelectRef -> select(action.ref)
            is CodeAction.Search -> search(action.word)
            CodeAction.CloseSearch -> closeSearch()
            CodeAction.TargetShown -> mutableState.update { it.copy(target = null) }
        }
    }

    private suspend fun reload() {
        val found = api.find(place)
        if (found == null) {
            mutableState.update { it.copy(isEmpty = true) }
            return
        }
        if (found.commit == loaded) return
        val path = found.place.path
        val target = path.ifEmpty { null }
        val above = if (found.entries == null || path.isEmpty()) foldersAbove(path) else foldersAbove(path) + path
        place = found.place.at("")
        val open = state.value.open + above
        val root = if (path.isEmpty()) found.entries else null
        val folders = api.folders(repository, found.commit, if (root == null) open + "" else open)
        files = SharedRead(viewModelScope) { api.files(repository, found.commit) }
        mutableState.update {
            it.copy(
                revision = place.revision,
                isTag = found.isTag,
                commit = found.commit,
                isEmpty = false,
                folders = if (root == null) folders else folders + ("" to root),
                open = open,
                target = target ?: it.target,
            )
        }
        state.value.search?.let { search(it.word) }
        val readme = documentApi.readme(place, found.commit)
        mutableState.update { it.copy(readme = readme) }
        loaded = found.commit
    }

    private fun toggle(folder: String) {
        val isOpen = folder in state.value.open
        mutableState.update {
            it.copy(open = if (isOpen) it.open - folder else it.open + folder, folderError = null)
        }
        val commit = state.value.commit ?: return
        if (isOpen || folder in state.value.folders) return
        tasks.readAlongside(
            onFailure = { e -> mutableState.update { it.copy(open = it.open - folder, folderError = e.message) } },
        ) {
            val read = api.folders(repository, commit, setOf(folder))
            // 読んでいる間に、別の版を選んでいることがある
            mutableState.update { if (it.commit == commit) it.copy(folders = it.folders + read) else it }
        }
    }

    /** 版を変える。同じ場所を見比べられるように、開いたフォルダーは開いたままにする */
    private fun select(ref: RefChoice) {
        if (ref.name == state.value.revision) return
        place = CodePlace(repository, ref.name)
        loaded = null
        files = null
        mutableState.update {
            it.copy(
                revision = ref.name,
                isTag = ref.isTag,
                commit = null,
                folders = emptyMap(),
                readme = null,
                search = it.search?.copy(hits = null),
                folderError = null,
            )
        }
        tasks.reload { reload() }
    }

    private fun search(word: String) {
        searching?.cancel()
        mutableState.update {
            val before = it.search?.takeIf { word.isNotBlank() }
            it.copy(search = FileSearch(word, before?.hits, before?.isCut == true))
        }
        val files = files ?: return
        if (word.isBlank()) return
        searching =
            viewModelScope.launch {
                val result =
                    try {
                        val all = files.get()
                        val hits = withContext(computation) { all.paths.findPaths(word) }
                        FileSearch(word, hits, all.isCut)
                    } catch (e: GitHubException) {
                        FileSearch(word, error = e.message)
                    }
                mutableState.update { it.copy(search = result) }
            }
    }

    private fun closeSearch() {
        searching?.cancel()
        mutableState.update { it.copy(search = null) }
    }
}

/** 利用者の操作 */
sealed interface CodeAction {
    /** フォルダーを開くか閉じる */
    data class Toggle(
        val folder: String,
    ) : CodeAction

    /** ブランチとタグの候補を探す */
    data class FindRefs(
        val word: String,
    ) : CodeAction

    data class SelectRef(
        val ref: RefChoice,
    ) : CodeAction

    /** ファイルを名前で探す */
    data class Search(
        val word: String,
    ) : CodeAction

    data object CloseSearch : CodeAction

    /** 初めに見せる場所を見せた */
    data object TargetShown : CodeAction
}

/** 名前で探した結果 */
data class FileSearch(
    val word: String,
    /** 見つけたパス。まだ探していないか、すべてのファイルを読んでいる間は null */
    val hits: List<String>? = null,
    /** ファイルが多すぎて、GitHub がすべては返さなかった */
    val isCut: Boolean = false,
    val error: String? = null,
)

data class CodeUiState(
    /** 見ているブランチ・タグ・コミットの名前。既定のブランチの名前をまだ読んでいなければ null */
    val revision: String? = null,
    val isTag: Boolean = false,
    /** [revision] が指すコミット。まだ読んでいなければ null */
    val commit: String? = null,
    /** コミットが 1 つも無い */
    val isEmpty: Boolean = false,
    /** 読んだフォルダーの中身。根のパスは空にする */
    val folders: Map<String, List<CodeEntry>> = emptyMap(),
    /** 開いたフォルダーのパス */
    val open: Set<String> = emptySet(),
    /** 画面に入るまで送って見せる場所 */
    val target: String? = null,
    val readme: Document? = null,
    val refs: Choices<RefChoice> = Choices(),
    /** 名前で探していなければ null */
    val search: FileSearch? = null,
    /** フォルダーを開けなかった理由 */
    val folderError: String? = null,
    val progress: Progress = Progress(),
)
