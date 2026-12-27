package dev.clomie.octavo.core.listing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.FoundPage
import dev.clomie.octavo.core.github.SEARCH_LIMIT
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 検索の言葉で見つけたものの一覧。[D] は、画面に見えた行だけを後から読む項目である */
class FoundViewModel<T : Any, D>(
    private val source: FoundSource<T, D>,
) : ViewModel() {
    private val mutableState = MutableStateFlow(FoundUiState<T, D>())
    val state: StateFlow<FoundUiState<T, D>> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private var query: String? = null

    /** 続きの位置は、検索の文ごとに違う */
    private var pages = pagesOf("")
    private val reader =
        PagedReader(
            tasks,
            key = source::idOf,
            load = { page -> pages.page(page) },
            shown = { state.value.list },
            onShow = { list -> mutableState.update { it.copy(list = list) } },
        )
    private val details =
        VisibleReader(
            tasks,
            source.detailChunk,
            source::details,
            onRead = { read -> mutableState.update { it.copy(details = it.details + read) } },
        )

    /** [next] に合うものを探す。同じ言葉なら、探した結果を残す。検索は 1 分に使える回数が決まっているためである */
    fun search(next: String) {
        if (next == query) return
        query = next
        pages = pagesOf(next)
        reader.clear()
        tasks.reload(reader::reload)
    }

    fun idOf(item: T): String = source.idOf(item)

    fun perform(action: FoundAction) =
        when (action) {
            FoundAction.Refresh -> refresh()
            FoundAction.ReadMore -> reader.readMore()
            is FoundAction.Show -> details.show(action.ids)
        }

    private fun refresh() =
        tasks.load(isShown = true) {
            reader.reload()
            details.reload()
        }

    private fun pagesOf(words: String) =
        CursorPages { after ->
            val found = source.find(words, after)
            // 言葉を変える前に始めた読み込みが、後から終わることがある
            if (words == query) {
                // 続きを読んでも、前のページの失敗は消さない
                mutableState.update {
                    it.copy(total = found.total, error = found.error ?: it.error.takeIf { after != null })
                }
            }
            found.nodes
        }
}

/** [FoundViewModel] が読むもの */
interface FoundSource<T, D> {
    /** [details] に 1 回で渡す数 */
    val detailChunk: Int get() = PagedReader.PAGE_SIZE

    /** 検索の [query] に合うもののうち、[after] の次のページ */
    suspend fun find(
        query: String,
        after: String?,
    ): FoundPage<T>

    fun idOf(item: T): String

    /** GitHub が計算に時間をかける項目 */
    suspend fun details(ids: List<String>): Map<String, D> = emptyMap()
}

data class FoundUiState<T, D>(
    /** まだ読んでいなければ null */
    val list: PagedList<T>? = null,
    val details: Map<String, D> = emptyMap(),
    /** 言葉に合う数 */
    val total: Int = 0,
    /** 読めないものがあったときの、GitHub の説明 */
    val error: String? = null,
    val progress: Progress = Progress(),
) {
    /** GitHub が検索で返す分をすべて読み、まだ残りがある */
    internal val isCut: Boolean get() = list != null && list.nextPage == null && total > SEARCH_LIMIT
}

sealed interface FoundAction {
    /** 同じ言葉で、もう一度探す */
    data object Refresh : FoundAction

    /** 一覧の最後が画面に入った */
    data object ReadMore : FoundAction

    /** [ids] の行が画面に見えた */
    data class Show(
        val ids: List<String>,
    ) : FoundAction
}
