package dev.clomie.octavo.core.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** PR に起きた出来事と、その並び順。PR の画面が、会話の ViewModel と並べて使う */
class TimelineViewModel(
    private val ref: PullRequestRef,
    private val api: TimelineApi,
    private val settings: JsonFile<DisplaySettings>,
) : ViewModel() {
    private val mutableState = MutableStateFlow(TimelineUiState(order = settings.state.value.activityOrder))
    val state: StateFlow<TimelineUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    init {
        viewModelScope.launch {
            settings.state.collect { display -> mutableState.update { it.copy(order = display.activityOrder) } }
        }
    }

    fun arrange(order: ActivityOrder) = tasks.runAlongside { settings.update { it.copy(activityOrder = order) } }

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
    /** 出来事と会話を見せる順 */
    val order: ActivityOrder = ActivityOrder.NewestFirst,
    val progress: Progress = Progress(),
    private val partialError: String? = null,
) {
    val error: String? get() = progress.error ?: partialError
}
