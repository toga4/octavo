package dev.clomie.octavo.feature.recheck

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.notes.Note
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.notes.sortedByPlace
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RecheckViewModel(
    private val ref: PullRequestRef,
    private val api: RecheckApi,
    private val notes: JsonFile<Notes>,
    computation: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val tracer = NoteTracer(ref, api, computation)
    private val mutableState = MutableStateFlow(RecheckUiState(ref, notes = handedNotes(notes.state.value)))
    val state: StateFlow<RecheckUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    init {
        viewModelScope.launch {
            notes.state.collect { saved -> mutableState.update { it.copy(notes = handedNotes(saved)) } }
        }
    }

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.commits == null) {
            val history = api.load(ref)
            // 先端が同じなら、調べ終えたコメントは変わらない
            val isSameHead = !byUser && history.headCommit == state.value.headCommit
            mutableState.update {
                it.copy(headCommit = history.headCommit, isMine = history.isMine, commits = history.commits)
            }
            if (!history.isMine) return@load
            val rest = state.value.notes.filterNot { isSameHead && it in state.value.traces }
            val traces = tracer.trace(rest, history)
            mutableState.update { it.copy(traces = it.traces + traces) }
        }

    fun perform(action: RecheckAction) =
        when (action) {
            is RecheckAction.HandAgain -> handAgain(action.note)
            is RecheckAction.Finish -> tasks.runAlongside { notes.update { it.remove(action.note.id) } }
        }

    /** 次は、今の行から直ったかを確かめられるように、コメントを今の行に付け直す */
    private fun handAgain(note: Note) {
        val renewed = state.value.renewed(note)
        if (renewed == note) return
        mutableState.update { it.copy(traces = it.traces + (renewed to Trace.Kept(renewed.anchor))) }
        tasks.runAlongside { notes.update { it.replace(renewed) } }
    }

    private fun handedNotes(saved: Notes): List<Note> = saved.of(ref).filter { it.isHanded }.sortedByPlace()
}

sealed interface RecheckAction {
    /** もう一度渡す */
    class HandAgain(
        val note: Note,
    ) : RecheckAction

    /** 確かめ終わったコメントを、端末から消す */
    class Finish(
        val note: Note,
    ) : RecheckAction
}
