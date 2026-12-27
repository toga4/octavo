package dev.clomie.octavo.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.code.RefApi
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.github.CheckSummary
import dev.clomie.octavo.core.github.CodePlace
import dev.clomie.octavo.core.listing.CursorPages
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.listing.VisibleReader
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** ファイルかフォルダーを変えたコミットの一覧 */
class HistoryViewModel(
    place: CodePlace,
    private val api: HistoryApi,
    refApi: RefApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(HistoryUiState(place))
    val state: StateFlow<HistoryUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val refs =
        ChoiceFinder(
            viewModelScope,
            search = { word -> refApi.all(place.repository, word) },
            onShow = { found -> mutableState.update { it.copy(refs = found) } },
        )

    /** 版ごとに作り直す。前の版の続きを読んでいる途中でも、続きの位置が混ざらない */
    private var pages = pagesOf(place)
    private val reader =
        PagedReader(
            tasks,
            key = { it.id },
            load = { number -> pages.page(number) },
            shown = { state.value.list },
            onShow = { list -> mutableState.update { it.copy(list = list) } },
        )

    private val checks =
        VisibleReader(
            tasks,
            chunkSize = 5,
            read = api::checks,
            onRead = { read -> mutableState.update { it.copy(checks = it.checks + read) } },
        )

    /** [byUser] が false なら、見せている内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser) { reload() }

    private suspend fun reload() {
        reader.reload()
        checks.reload()
    }

    fun perform(action: HistoryAction) {
        when (action) {
            is HistoryAction.FindRefs -> refs.find(action.word)
            is HistoryAction.SelectRef -> select(action.ref)
            HistoryAction.ReadMore -> reader.readMore()
            is HistoryAction.Show -> show(action.ids)
        }
    }

    /** 同じ場所の、別の版の履歴に変える */
    private fun select(ref: RefChoice) {
        val place = state.value.place
        if (ref.name == place.revision) return
        val next = place.copy(revision = ref.name)
        pages = pagesOf(next)
        reader.clear()
        mutableState.update { it.copy(place = next, isTag = ref.isTag) }
        tasks.reload { reload() }
    }

    private fun show(ids: List<String>) {
        val items =
            state.value.list
                ?.items
                .orEmpty()
        checks.show(ids.filter { id -> items.any { it.id == id } })
    }

    private fun pagesOf(place: CodePlace): CursorPages<HistoryItem> {
        var found = place
        return CursorPages { after ->
            val page = api.page(found, after)
            found = page.place
            mutableState.update {
                val known = it.copy(defaultBranch = page.defaultBranch)
                if (it.place == place) known.copy(place = page.place, isTag = page.isTag) else known
            }
            page.items
        }
    }
}

/** 利用者の操作 */
sealed interface HistoryAction {
    /** ブランチとタグの候補を探す */
    data class FindRefs(
        val word: String,
    ) : HistoryAction

    data class SelectRef(
        val ref: RefChoice,
    ) : HistoryAction

    /** [ids] の行が画面に見えた */
    data class Show(
        val ids: List<String>,
    ) : HistoryAction

    /** 一覧の最後が画面に入った */
    data object ReadMore : HistoryAction
}

data class HistoryUiState(
    /** 履歴を見ている場所。既定のブランチの名前をまだ読んでいなければ、版が null になる */
    val place: CodePlace,
    val isTag: Boolean = false,
    /** リポジトリの既定のブランチ。まだ読んでいなければ null */
    val defaultBranch: String? = null,
    /** まだ読んでいなければ null */
    val list: PagedList<HistoryItem>? = null,
    /** [HistoryItem.id] ごとの CI の結果。画面に見えた行の分だけを読む */
    val checks: Map<String, CheckSummary> = emptyMap(),
    val refs: Choices<RefChoice> = Choices(),
    val progress: Progress = Progress(),
) {
    /** 既定のブランチを見ている。既定のブランチをまだ読んでいなければ、そうみなす */
    val isDefault: Boolean get() = !isTag && (defaultBranch == null || place.revision == defaultBranch)

    val isLoading: Boolean get() = progress.isLoading || (list == null && progress.error == null)
}

/** 続けて並べる、同じ日のコミット */
data class DayOfHistory(
    val date: LocalDate,
    val items: List<HistoryItem>,
)

/** 日ごとに分ける。並び順は変えないため、時計のずれた端末で作ったコミットが挟まると、同じ日が 2 回出る */
internal fun List<HistoryItem>.byDay(zone: TimeZone): List<DayOfHistory> {
    val days = mutableListOf<DayOfHistory>()
    for (item in this) {
        val date =
            item.commit.committedAt
                .toLocalDateTime(zone)
                .date
        val last = days.lastOrNull()
        if (last?.date == date) {
            days[days.lastIndex] = last.copy(items = last.items + item)
        } else {
            days += DayOfHistory(date, listOf(item))
        }
    }
    return days
}
