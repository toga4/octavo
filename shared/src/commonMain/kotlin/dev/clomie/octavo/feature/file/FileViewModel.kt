package dev.clomie.octavo.feature.file

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.code.DocumentApi
import dev.clomie.octavo.core.code.Revision
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.github.LineRange
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 1 つのファイルの中身 */
class FileViewModel(
    place: CodePlace,
    /** 読むコミット。null なら、[place] の版が今指すコミット */
    private val commit: String?,
    /** 初めに選んで見せる行 */
    lines: LineRange?,
    private val api: FileApi,
    private val documentApi: DocumentApi,
    private val settings: JsonFile<DisplaySettings>,
) : ViewModel() {
    private val mutableState =
        MutableStateFlow(FileUiState(place, selection = lines, target = lines?.first, display = settings.state.value))
    val state: StateFlow<FileUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    init {
        viewModelScope.launch {
            settings.state.collect { display -> mutableState.update { it.copy(display = display) } }
        }
        load()
    }

    /** まだ読めていないものを読む。コミットの中身は変わらないため、読めたものは読み直さない */
    fun load() = tasks.load(isShown = true) { read() }

    fun perform(action: FileAction) {
        when (action) {
            is FileAction.SelectLine -> mutableState.update { it.copy(selection = it.selection.with(action.number)) }
            is FileAction.SelectView -> select(action.view)
            is FileAction.SelectLineDisplay -> set { it.copy(fileDisplay = action.lineDisplay) }
            is FileAction.SetCodeSize -> set { it.withCodeSize(action.size) }
            FileAction.ClearSelection -> mutableState.update { it.copy(selection = null) }
            FileAction.TargetShown -> mutableState.update { it.copy(target = null) }
        }
    }

    private suspend fun read() {
        if (state.value.file == null) {
            when (val opened = api.open(state.value.place, commit)) {
                is Opened.Folder -> mutableState.update { it.copy(folder = opened.place) }
                is Opened.File -> mutableState.update { it.show(opened.file) }
            }
        }
        val now = state.value
        val file = now.file?.takeIf { it.isDocument && now.view == FileView.Preview }
        if (file == null || now.document != null) return
        val document = documentApi.read(file.place, file.commit)
        mutableState.update { it.copy(document = document) }
    }

    private fun select(view: FileView) {
        mutableState.update { it.copy(view = view, selection = null) }
        if (view == FileView.Preview) load()
    }

    private fun set(change: (DisplaySettings) -> DisplaySettings) = tasks.runAlongside { settings.update(change) }
}

/** ファイルの見せ方 */
enum class FileView {
    /** 整えた文書か、画像 */
    Preview,

    /** 書いてあるままの文 */
    Source,
}

/** 利用者の操作 */
sealed interface FileAction {
    /** 行を選ぶ。1 行を選んでいれば、その行からここまでを選ぶ */
    data class SelectLine(
        val number: Int,
    ) : FileAction

    data object ClearSelection : FileAction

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
    val selection: LineRange? = null,
    /** 画面に入るまで送って見せる行 */
    val target: Int? = null,
    val display: DisplaySettings = DisplaySettings(),
    val progress: Progress = Progress(),
) {
    /** 見ている版。既定のブランチの名前をまだ読んでいなければ null */
    val revision: Revision? get() = place.revision?.let { Revision(it, isTag = file?.isTag == true) }

    /** 見せ方を切り替えられる */
    val hasViews: Boolean get() = file?.code != null && (file.isDocument || file.imageUrl != null)

    /** 人に渡すための、選んだ行の URL。後で別の行を指さないように、コミットを固定する */
    fun permalink(): String = place.copy(revision = file?.commit ?: place.revision).url(selection)

    /** ブランチかタグの、いつも最新の内容を指す URL。コミットを見ていれば null */
    fun branchLink(): String? = if (revision?.isCommit == true) null else place.url(selection)

    /** 選んだ行のコード */
    fun selectedCode(): String {
        val lines = file?.code?.lines ?: return ""
        val range = selection ?: return ""
        return lines.filterIndexed { index, _ -> index + 1 in range }.joinToString("\n") { it.source }
    }

    internal fun show(file: OpenedFile): FileUiState {
        // 行を指すリンクから開いたときは、その行のある元の文を見せる
        val showsPreview = (file.isDocument || file.imageUrl != null) && selection == null
        return copy(place = file.place, file = file, view = if (showsPreview) FileView.Preview else FileView.Source)
    }
}

/** 選んだ行に [line] を足す。範囲を選んでいれば選び直し、選んでいる 1 行を押したら外す */
private fun LineRange?.with(line: Int): LineRange? =
    when {
        this == null || first != last -> LineRange(line)
        line == first -> null
        else -> LineRange(minOf(first, line), maxOf(first, line))
    }
