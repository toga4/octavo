package dev.clomie.octavo.feature.summaries

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.listing.Order
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.pick.NameChoice
import dev.clomie.octavo.core.repository.RepositorySummary
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.SharedRead
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** 1 人が持つか、star を付けたリポジトリの一覧 */
class SummariesViewModel(
    private val source: SummarySource,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SummariesUiState(source.orders))
    val state: StateFlow<SummariesUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** 今の一覧を読んだ条件。言葉を打っている間は、[SummariesUiState.filter] より古い */
    private var applied = state.value.filter
    private var pages = source.open(applied)
    private val reader =
        PagedReader(
            tasks,
            key = { it.ref },
            load = ::read,
            shown = { state.value.list },
            onShow = { list -> mutableState.update { it.copy(list = list) } },
        )
    private val allLanguages = SharedRead(viewModelScope) { source.languages().map(::NameChoice) }
    private val languages =
        ChoiceFinder(
            viewModelScope,
            search = { word -> allLanguages.get().filter { it.matches(word) } },
            onShow = { found -> mutableState.update { it.copy(languages = found) } },
        )
    private var typing: Job? = null

    /** [byUser] が false なら、見せている内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) {
        if (byUser) source.forget()
        tasks.load(isShown = byUser) { reader.reload() }
    }

    fun perform(action: SummariesAction) {
        when (action) {
            is SummariesAction.Filter -> filter(action.filter)
            is SummariesAction.FindLanguages -> languages.find(action.word)
            SummariesAction.ReadMore -> reader.readMore()
        }
    }

    private fun filter(next: SummaryFilter) {
        val before = state.value.filter
        if (next == before) return
        mutableState.update { it.copy(filter = next) }
        typing?.cancel()
        // 1 文字ごとに読まず、入力が止まってから読む
        val isTyping = next == before.copy(words = next.words)
        if (!isTyping) return restart(next)
        typing =
            viewModelScope.launch {
                delay(TYPING_PAUSE)
                restart(next)
            }
    }

    private fun restart(filter: SummaryFilter) {
        applied = filter
        pages = source.open(filter)
        reader.clear()
        tasks.reload(reader::reload)
    }

    private suspend fun read(number: Int) =
        pages.let { opened ->
            val page = opened.page(number)
            // 条件を変える前に始めた読み込みが、後から終わることがある
            if (opened === pages) mutableState.update { it.copy(isCut = page.isCut, error = page.error) }
            page.list
        }

    private companion object {
        val TYPING_PAUSE = 400.milliseconds
    }
}

/** 利用者の操作 */
sealed interface SummariesAction {
    data class Filter(
        val filter: SummaryFilter,
    ) : SummariesAction

    /** 絞り込みに使う言語の候補を探す */
    data class FindLanguages(
        val word: String,
    ) : SummariesAction

    /** 一覧の最後が画面に入った */
    data object ReadMore : SummariesAction
}

data class SummariesUiState(
    /** 並べる順に選べる基準 */
    val orders: List<SummaryOrder>,
    val filter: SummaryFilter = SummaryFilter(Order(orders.first())),
    /** まだ読んでいないか、絞り込みを変えて読み直していれば null */
    val list: PagedList<RepositorySummary>? = null,
    /** 多すぎて、GitHub から読めないものがある */
    val isCut: Boolean = false,
    /** 一部を読めなかったときの、GitHub の説明 */
    val error: String? = null,
    val languages: Choices<NameChoice> = Choices(),
    val progress: Progress = Progress(),
) {
    val isLoading: Boolean get() = progress.isLoading || (list == null && progress.error == null)
}
