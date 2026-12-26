package dev.clomie.octavo.core.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.ItemRef
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** PR か Issue に起きた出来事。PR と Issue の画面が、それぞれの ViewModel と並べて使う */
class TimelineViewModel(
    private val ref: ItemRef,
    private val api: TimelineApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(TimelineUiState())
    val state: StateFlow<TimelineUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** [byUser] が false のときは、表示中の出来事を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) = tasks.load(isShown = byUser || state.value.activities == null) { load() }

    /** ラベルのような、出来事になる変更を GitHub に送り終えた */
    fun reload() = tasks.reload { load() }

    private suspend fun load() {
        val loaded = api.load(ref)
        mutableState.update { it.copy(activities = loaded.activities, partialError = loaded.error) }
    }
}

data class TimelineUiState(
    /** 起きた順。まだ読んでいなければ null */
    val activities: List<Activity>? = null,
    val progress: Progress = Progress(),
    private val partialError: String? = null,
) {
    val error: String? get() = progress.error ?: partialError
}
