package dev.clomie.octavo.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 利用者の草のグラフと、月ごとの活動 */
class ActivityViewModel(
    private val login: String,
    private val api: ActivityApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ActivityUiState())
    val state: StateFlow<ActivityUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** 読んでいる途中の月 */
    private var reading: String? = null

    fun refresh() = tasks.load(isShown = false, ::read)

    fun perform(action: ActivityAction) {
        when (action) {
            is ActivityAction.SelectYear -> {
                selectYear(action.year)
            }

            is ActivityAction.SelectDay -> {
                mutableState.update {
                    it.copy(day = action.day.takeIf { day -> day != it.day })
                }
            }

            is ActivityAction.Toggle -> {
                mutableState.update { it.copy(open = it.open.toggle(action.key)) }
            }

            ActivityAction.ReadMore -> {
                readMore()
            }
        }
    }

    private fun selectYear(year: Int?) {
        if (year == state.value.year) return
        mutableState.update { it.copy(year = year, calendar = null, day = null, moreError = null) }
        tasks.reload(::read)
    }

    private suspend fun read() {
        val found = api.calendar(login, state.value.year)
        val known = state.value.months
        mutableState.update { state ->
            val years = (found.years + listOfNotNull(state.year)).distinct().sortedDescending()
            state.copy(calendar = found.calendar, years = years)
        }
        // 見せている月に新しい活動が増えていたら、消さずに読み直す
        for (month in found.calendar.months) {
            val shown = known[month.key] ?: continue
            if (shown.month.count != month.count) keep(api.month(login, month))
        }
    }

    /** まだ読んでいない、いちばん新しい月を読む */
    private fun readMore() {
        val month = state.value.nextMonth ?: return
        if (reading == month.key) return
        reading = month.key
        mutableState.update { it.copy(moreError = null) }
        tasks.readAlongside(
            onFailure = { problem ->
                reading = null
                mutableState.update { it.copy(moreError = problem.message) }
            },
        ) {
            val activity = api.month(login, month)
            reading = null
            keep(activity)
        }
    }

    private fun keep(activity: MonthActivity) =
        mutableState.update { it.copy(months = it.months + (activity.month.key to activity)) }

    private fun Set<String>.toggle(key: String) = if (key in this) this - key else this + key
}

/** 利用者の操作 */
sealed interface ActivityAction {
    /** null なら、今日までの 1 年 */
    data class SelectYear(
        val year: Int?,
    ) : ActivityAction

    /** 数を見る日を選ぶ。同じ日をもう一度選ぶと、やめる */
    data class SelectDay(
        val day: ContributionDay,
    ) : ActivityAction

    /** リポジトリの中の PR か Issue を、開くか閉じる */
    data class Toggle(
        val key: String,
    ) : ActivityAction

    /** 並んでいる月の最後が画面に入った */
    data object ReadMore : ActivityAction
}

data class ActivityUiState(
    /** 見せている年。null なら、今日までの 1 年 */
    val year: Int? = null,
    /** 選べる年。見せている年は、GitHub が返さなくても残す */
    val years: List<Int> = emptyList(),
    /** まだ読んでいないか、年を変えて読み直していれば null */
    val calendar: ContributionCalendar? = null,
    val day: ContributionDay? = null,
    /** 読んだ月。[ActiveMonth.key] ごとに持つ */
    internal val months: Map<String, MonthActivity> = emptyMap(),
    /** 中身を開いたリポジトリ */
    val open: Set<String> = emptySet(),
    internal val moreError: String? = null,
    val progress: Progress = Progress(),
) {
    internal val nextMonth: ActiveMonth? get() = calendar?.months?.firstOrNull { it.key !in months }

    /** 新しい月から順に、続けて読めたところまで */
    val list: PagedList<MonthActivity>?
        get() {
            val active = calendar?.months ?: return null
            val shown = active.mapNotNull { months[it.key] }
            return PagedList(shown, (shown.size + 1).takeIf { nextMonth != null }, moreError)
        }
}
