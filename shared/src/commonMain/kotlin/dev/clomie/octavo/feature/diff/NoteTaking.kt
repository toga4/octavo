package dev.clomie.octavo.feature.diff

import dev.clomie.octavo.core.checks.ChecksApi
import dev.clomie.octavo.core.checks.FailureFinder
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.notes.Notes
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** コメントを書くために使うもの */
class NoteTools(
    val notes: JsonFile<Notes>,
    val checksApi: ChecksApi,
    val peopleApi: PeopleApi,
)

/** PR の差分で行を選び、自分のコメントを付ける操作。[state] の、コメントにかかわる項目を変える */
internal class NoteTaking(
    private val ref: PullRequestRef,
    tools: NoteTools,
    private val state: MutableStateFlow<DiffUiState>,
    private val tasks: TaskRunner,
    scope: CoroutineScope,
) {
    private val notes = tools.notes
    private val finder =
        PeopleFinder(ref, tools.peopleApi, scope) { people -> state.update { it.copy(people = people) } }
    private val failures =
        FailureFinder(ref, tools.checksApi, scope) { found -> state.update { it.copy(failures = found) } }

    init {
        scope.launch {
            notes.state.collect { saved -> state.update { it.copy(notes = saved.of(ref)) } }
        }
    }

    fun perform(action: NoteAction) {
        when (action) {
            is NoteAction.SelectLine -> state.update { it.select(action.path, action.row) }
            is NoteAction.MoveSelection -> state.update { it.moveSelection(action.edge, action.to) }
            is NoteAction.ClearSelection -> state.update { it.copy(selection = null) }
            is NoteAction.Add -> add(action.text)
            is NoteAction.FindPeople -> finder.find(action.word)
            NoteAction.DraftCleared -> state.update { it.copy(isNoteSaved = false) }
            is NoteAction.Remove -> change { it.remove(action.id) }
            NoteAction.FindFailures -> failures.find()
            is NoteAction.Hand -> change { it.hand(action.ids) }
        }
    }

    /** 保存できなければ、選んだ行と書きかけの文を残し、保存し直せるようにする */
    private fun add(text: String) {
        val shown = state.value
        val path = shown.selection?.path ?: return
        val anchor = shown.selectionAnchor ?: return
        val body = text.trim()
        if (body.isEmpty() || shown.isSavingNote) return
        state.update { it.copy(isSavingNote = true) }
        tasks.runAlongside {
            try {
                notes.update { it.add(ref, shown.headCommit, path, anchor, body) }
                state.update { it.noteSaved() }
            } finally {
                state.update { it.copy(isSavingNote = false) }
            }
        }
    }

    private fun change(transform: (Notes) -> Notes) {
        tasks.runAlongside { notes.update(transform) }
    }
}
