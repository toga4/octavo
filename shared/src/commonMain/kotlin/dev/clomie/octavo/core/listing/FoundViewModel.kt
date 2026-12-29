package dev.clomie.octavo.core.listing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.FoundPage
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** 検索の言葉で見つけたものの一覧。[D] は、画面に見えた行だけを後から読む項目である */
class FoundViewModel<T : Any, D>(
    private val source: FoundSource<T, D>,
) : ViewModel() {
    val state: StateFlow<FoundUiState<T, D>>
        field = MutableStateFlow(FoundUiState<T, D>())

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }
    private val reader =
        QueryReader(
            tasks,
            key = source::idOf,
            find = source::find,
            onChange = { found -> state.update { it.copy(found = found) } },
        )
    private val details =
        VisibleReader(
            tasks,
            source.detailChunk,
            read = { ids ->
                source.details(ids, known = state.value.details.keys) { read ->
                    state.update { it.copy(details = it.details + read) }
                }
            },
        )

    fun search(query: String) = reader.search(query)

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

    /** GitHub が計算に時間をかける項目を読み、読めたものから [onRead] に渡す。[known] は、前に読んだ項目を見せているものである */
    suspend fun details(
        ids: List<String>,
        known: Set<String>,
        onRead: (Map<String, D>) -> Unit,
    ) = Unit
}

data class FoundUiState<T, D>(
    val found: QueryResult<T> = QueryResult(),
    val details: Map<String, D> = emptyMap(),
    val progress: Progress = Progress(),
)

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
