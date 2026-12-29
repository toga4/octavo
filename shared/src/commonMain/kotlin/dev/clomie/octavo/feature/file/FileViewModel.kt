package dev.clomie.octavo.feature.file

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.code.CodeHit
import dev.clomie.octavo.core.code.CodeSpot
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.code.DocumentApi
import dev.clomie.octavo.core.code.Revision
import dev.clomie.octavo.core.code.spotOf
import dev.clomie.octavo.core.find.FindAction
import dev.clomie.octavo.core.find.Finder
import dev.clomie.octavo.core.find.Finding
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.listing.VisibleReader
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 開くファイルと、初めの見せ方 */
data class FileStart(
    val place: CodePlace,
    /** 読むコミット。null なら、[place] の版が今指すコミット */
    val commit: String? = null,
    /** 初めに選んで見せる行 */
    val lines: LineRange? = null,
    /** 行ごとに、最後に変えたコミットを見せる */
    val isBlame: Boolean = false,
    /** 選ばずに、初めに見せる行 */
    val line: Int? = null,
    /** 印を付けて見せる名前 */
    val name: String? = null,
    /** [line] の [name] の、定義と参照元を見せる */
    val showsUsages: Boolean = false,
    /** 初めに見せる、検索で見つけた所 */
    val hit: CodeHit? = null,
)

/** 1 つのファイルの中身 */
class FileViewModel(
    private val start: FileStart,
    private val api: FileApi,
    private val blameApi: BlameApi,
    usageApi: UsageApi,
    private val documentApi: DocumentApi,
    private val settings: JsonFile<DisplaySettings>,
    computation: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    val state: StateFlow<FileUiState>
        field =
        MutableStateFlow(
            FileUiState(
                start.place,
                view = if (start.isBlame) FileView.Blame else FileView.Source,
                selection = start.lines,
                target = start.lines?.first ?: start.line,
                name = start.name,
                hit = start.hit,
                display = settings.state.value,
            ),
        )

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    private val commits =
        VisibleReader(
            tasks,
            chunkSize = 20,
            read = { ids ->
                val read = blameApi.commits(state.value.place.path, ids)
                state.update { it.copy(commits = it.commits + read) }
            },
        )

    private val usages =
        UsageSearch(viewModelScope, usageApi) { found -> state.update { it.copy(usages = found) } }

    private val finder =
        Finder(
            viewModelScope,
            computation,
            find = { word ->
                state.value.file
                    ?.code
                    ?.search(word)
                    .orEmpty()
            },
            current = { state.value.found },
            update = { change -> state.update { it.copy(found = change(it.found)) } },
            firstOf = { hits -> hits.indexOfFirst { it.place >= (visible.firstOrNull() ?: 0) }.coerceAtLeast(0) },
        )

    /** 画面に見えている行の番号 */
    private var visible = emptyList<Int>()

    init {
        viewModelScope.launch {
            settings.state.collect { display -> state.update { it.copy(display = display) } }
        }
        load()
    }

    /** まだ読めていないものを読む。コミットの中身は変わらないため、読めたものは読み直さない */
    fun load() = tasks.load(isShown = true) { read() }

    fun perform(action: FileAction) {
        when (action) {
            is FileAction.SelectLine -> {
                closeUsages()
                state.update { it.copy(selection = it.selection.with(action.number)) }
            }

            is FileAction.Find -> {
                finder.perform(action.action)
            }

            is FileAction.SelectView -> {
                select(action.view)
            }

            is FileAction.SelectLineDisplay -> {
                set { it.copy(fileDisplay = action.lineDisplay) }
            }

            is FileAction.SetCodeSize -> {
                set { it.withCodeSize(action.size) }
            }

            FileAction.ClearSelection -> {
                state.update { it.copy(selection = null) }
            }

            FileAction.TargetShown -> {
                state.update { it.copy(target = null) }
            }

            is FileAction.ShowLines -> {
                showLines(action.numbers)
            }

            is FileAction.OpenBefore -> {
                openBefore(action.range)
            }

            is FileAction.FindUsages -> {
                findUsages(action.name, action.number)
            }

            FileAction.CloseUsages -> {
                closeUsages()
            }

            is FileAction.OpenUsage -> {
                // 戻ると今の行と一覧に戻れるように、同じファイルの行も、別の画面として開く
                state.update {
                    val place = it.place.copy(path = action.usage.path)
                    it.copy(next = FileStart(place, it.file?.commit, line = action.usage.number, name = it.name))
                }
            }

            FileAction.NextOpened -> {
                state.update { it.copy(next = null) }
            }
        }
    }

    /** 見ているブランチの先端に [commit] を足したため、その内容に入れ替える。行がずれるため、選んだ行は外す */
    fun showCommitted(commit: String) =
        tasks.reload {
            val opened = api.open(start.place, commit)
            if (opened is Opened.File) {
                closeUsages()
                state.update {
                    it.copy(file = opened.file, document = null, blame = null, spot = null, selection = null)
                }
                finder.refresh()
            }
            read()
        }

    private suspend fun read() {
        if (state.value.file == null) {
            when (val opened = api.open(start.place, start.commit)) {
                is Opened.Folder -> {
                    state.update { it.copy(folder = opened.place) }
                }

                is Opened.File -> {
                    state.update { it.show(opened.file) }
                    if (start.showsUsages && start.name != null && start.line != null) {
                        findUsages(start.name, start.line)
                    }
                }
            }
        }
        // 読んでいる間に、見せ方を変えていることがある
        do {
            val hasRead = readForView()
        } while (hasRead)
    }

    /** 今の見せ方に足りないものを読む。足りていれば false を返す */
    private suspend fun readForView(): Boolean {
        val now = state.value
        val file = now.file ?: return false
        when {
            now.view == FileView.Preview && file.isDocument && now.document == null -> {
                val document = documentApi.read(file.place, file.commit)
                state.update { it.copy(document = document) }
            }

            now.view == FileView.Blame && now.blame == null -> {
                val blame = blameApi.blame(file.place, file.commit)
                state.update { it.copy(blame = blame) }
                showLines(visible)
            }

            else -> {
                return false
            }
        }
        return true
    }

    private fun findUsages(
        name: String,
        number: Int,
    ) {
        val file = state.value.file ?: return
        state.update { it.copy(name = name) }
        usages.start(file, name, number)
    }

    private fun closeUsages() {
        usages.stop()
        state.update { it.copy(name = null, usages = null) }
    }

    private fun select(view: FileView) {
        if (view == FileView.Preview) {
            closeUsages()
            finder.perform(FindAction.Close)
        }
        state.update {
            // 整えた文書には、行が無い
            val hasLines = view != FileView.Preview && it.view != FileView.Preview
            it.copy(view = view, selection = it.selection.takeIf { hasLines })
        }
        if (view != FileView.Source) load()
        showLines(visible)
    }

    /** 見えている行を最後に変えたコミットだけを読む */
    private fun showLines(numbers: List<Int>) {
        visible = numbers
        val now = state.value
        val blame = now.blame?.takeIf { now.view == FileView.Blame } ?: return
        commits.show(numbers.mapNotNull { blame.at(it)?.commitId }.distinct())
    }

    /** [range] を変えたコミットの、1 つ前の時点のファイルを開く */
    private fun openBefore(range: BlameRange) =
        tasks.load(isShown = true) {
            val now = state.value
            val commit = now.commits[range.commitId] ?: return@load
            val place = now.file?.let { blameApi.before(now.place, it.commit, commit) }
            state.update {
                if (place != null) {
                    it.copy(next = FileStart(place, place.revision, isBlame = true, line = range.lines.first))
                } else {
                    // もう一度押せないようにする
                    it.copy(commits = it.commits + (range.commitId to commit.copy(parent = null)))
                }
            }
            if (place == null) throw GitHubException.Refused("This file does not exist before this commit")
        }

    private fun set(change: (DisplaySettings) -> DisplaySettings) = tasks.runAlongside { settings.update(change) }
}

/** ファイルの見せ方 */
enum class FileView {
    /** 整えた文書か、画像 */
    Preview,

    /** 書いてあるままの文 */
    Source,

    /** 書いてあるままの文と、行ごとの最後に変えたコミット */
    Blame,
}

/** 利用者の操作 */
sealed interface FileAction {
    /** 行を選ぶ。1 行を選んでいれば、その行からここまでを選ぶ */
    data class SelectLine(
        val number: Int,
    ) : FileAction

    data object ClearSelection : FileAction

    /** コードの中を探す */
    data class Find(
        val action: FindAction,
    ) : FileAction

    data class SelectView(
        val view: FileView,
    ) : FileAction

    /** 長い行を、折り返すか横に送る */
    data class SelectLineDisplay(
        val lineDisplay: LineDisplay,
    ) : FileAction

    data class SetCodeSize(
        val size: Int,
    ) : FileAction

    /** 初めに見せる行を見せた */
    data object TargetShown : FileAction

    /** [numbers] の行が画面に見えた */
    data class ShowLines(
        val numbers: List<Int>,
    ) : FileAction

    /** [range] を変えたコミットの、1 つ前の時点を開く */
    data class OpenBefore(
        val range: BlameRange,
    ) : FileAction

    /** [number] 行目の [name] の、定義と参照元を探す */
    data class FindUsages(
        val name: String,
        val number: Int,
    ) : FileAction

    data object CloseUsages : FileAction

    /** 見つけた行を開く */
    data class OpenUsage(
        val usage: Usage,
    ) : FileAction

    /** [FileUiState.next] を開いた */
    data object NextOpened : FileAction
}

data class FileUiState(
    val place: CodePlace,
    /** まだ読んでいなければ null */
    val file: OpenedFile? = null,
    /** 開いたものがフォルダーだったときの、その場所 */
    val folder: CodePlace? = null,
    val view: FileView = FileView.Source,
    /** 整えた文書。まだ読んでいなければ null */
    val document: Document? = null,
    /** 行ごとの最後に変えたコミット。まだ読んでいなければ null */
    val blame: Blame? = null,
    /** [BlameRange.commitId] ごとのコミットの内容。画面に見えた行の分だけを読む */
    val commits: Map<String, BlamedCommit> = emptyMap(),
    /** 印を付けて見せる名前 */
    val name: String? = null,
    /** 検索で見つけて、開いた所 */
    val hit: CodeHit? = null,
    /** [hit] を、読んだファイルの中から探した所 */
    val spot: CodeSpot? = null,
    /** [name] の定義と参照元。一覧を閉じていれば null */
    val usages: Usages? = null,
    /** 次に開く、別の行か、前の時点のファイル */
    val next: FileStart? = null,
    val selection: LineRange? = null,
    /** コードの中で探している言葉と、見つけた行 */
    val found: Finding<Int> = Finding(),
    /** 画面に入るまで送って見せる行 */
    val target: Int? = null,
    val display: DisplaySettings = DisplaySettings(),
    val progress: Progress = Progress(),
) {
    /** 見ている版。既定のブランチの名前をまだ読んでいなければ null */
    val revision: Revision? get() = place.revision?.let { Revision(it, isTag = file?.isTag == true) }

    /** 見せ方を切り替えられる */
    val hasViews: Boolean get() = file?.code != null && (file.isDocument || file.imageUrl != null)

    /** 整えた見せ方で見せている文書。画像やコードを見せていれば null */
    val shownDocument: Document? get() = document?.takeIf { view == FileView.Preview && file?.imageUrl == null }

    /** コードを見せていて、その中を探せる */
    val canFind: Boolean get() = view != FileView.Preview && file?.code != null

    /** GitHub の Web で、今の見せ方と同じ内容を見る URL */
    val webUrl: String get() = if (view == FileView.Blame) place.blameUrl(selection) else place.url(selection)

    /** 人に渡すための、選んだ行の URL。後で別の行を指さないように、コミットを固定する */
    fun permalink(): String = place.copy(revision = file?.commit ?: place.revision).url(selection)

    /** ブランチかタグの、いつも最新の内容を指す URL。コミットを見ていれば null */
    fun branchLink(): String? = if (revision?.isCommit == true) null else place.url(selection)

    /** 選んだ行のコード */
    fun selectedCode(): String = selection?.let { file?.code?.sourceOf(it) }.orEmpty()

    internal fun show(file: OpenedFile): FileUiState {
        val canPreview = file.isDocument || file.imageUrl != null
        val shown =
            when {
                view == FileView.Blame && file.code != null -> FileView.Blame

                // 行を指すリンクと検索から開いたときは、その行のある元の文を見せる
                canPreview && selection == null && hit == null -> FileView.Preview

                else -> FileView.Source
            }
        val spot = hit?.let { file.code?.lines?.spotOf(it) }
        return copy(place = file.place, file = file, view = shown, spot = spot, target = spot?.number ?: target)
    }
}

/** 選んだ行に [line] を足す。範囲を選んでいれば選び直し、選んでいる 1 行を押したら外す */
private fun LineRange?.with(line: Int): LineRange? =
    when {
        this == null || first != last -> LineRange(line)
        line == first -> null
        else -> LineRange(minOf(first, line), maxOf(first, line))
    }
