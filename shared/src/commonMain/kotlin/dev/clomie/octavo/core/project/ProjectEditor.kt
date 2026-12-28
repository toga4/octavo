package dev.clomie.octavo.core.project

import dev.clomie.octavo.core.field.Field
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.TrackedRef
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.InstantChanges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.launch

/** PR か Issue が入っている Project での操作 */
sealed interface ProjectAction {
    /** 題名が [word] に合う、入れる Project の候補を探す */
    data class Find(
        val word: String,
    ) : ProjectAction

    data class Add(
        val project: ProjectTarget,
    ) : ProjectAction

    /** 入っている Project の [entry] を変える */
    sealed interface Change : ProjectAction {
        val entry: ProjectEntry
    }

    /** null なら外す */
    data class SetField(
        override val entry: ProjectEntry,
        val field: Field,
        val value: FieldValue?,
    ) : Change

    data class SetArchived(
        override val entry: ProjectEntry,
        val isOn: Boolean,
    ) : Change

    data class Remove(
        override val entry: ProjectEntry,
    ) : Change
}

/** 画面が見せている PR か Issue の [ItemProjects] を変える */
class ProjectEditor<T : Any>(
    ref: TrackedRef,
    private val api: ProjectItemApi,
    private val scope: CoroutineScope,
    private val changes: InstantChanges<T>,
    /** 候補を見つけたときに、画面の状態を変える */
    onFind: (Choices<ProjectTarget>) -> Unit,
    /** PR か Issue の [ItemProjects] を変えたものを返す */
    private val edit: (T, (ItemProjects) -> ItemProjects) -> T,
    /** 進行を見せずに、PR か Issue を読み直す */
    private val refresh: () -> Unit = {},
) {
    private val finder = ChoiceFinder(scope, search = { word -> api.candidates(ref, word, onAccess = refresh) }, onFind)

    /** [contentId] は、PR か Issue の ID である */
    fun perform(
        contentId: String,
        action: ProjectAction,
    ) = when (action) {
        is ProjectAction.Find -> finder.find(action.word)
        is ProjectAction.Add -> add(contentId, action.project)
        is ProjectAction.Change -> action.entry.id?.let { change(it, action) } ?: Unit
    }

    /**
     * 項目の ID と付けられる値を、足した後に読んで見せる。
     *
     * Project の自動の設定は、足した数秒後に初めの Status を付けるため、間を空けて、もう 1 回読む。
     */
    private fun add(
        contentId: String,
        project: ProjectTarget,
    ) = changes.perform({ item -> edit(item) { it.add(project) } }, reloadsAfter = true) {
        api.add(project, contentId)
        val _ =
            scope.launch {
                delay(AUTOMATION_PAUSE)
                refresh()
            }
    }

    private fun change(
        itemId: String,
        action: ProjectAction.Change,
    ) {
        val entry = action.entry
        when (action) {
            is ProjectAction.SetField -> {
                val definition = entry.definitions.find { it.id == action.field.id } ?: return
                perform(entry, { it.set(action.field, action.value) }) {
                    api.setField(entry.project, itemId, definition, action.value)
                }
            }

            is ProjectAction.SetArchived -> {
                perform(entry, { it.copy(isArchived = action.isOn) }) {
                    api.setArchived(entry.project, itemId, action.isOn)
                }
            }

            is ProjectAction.Remove -> {
                perform(entry, { null }) { api.remove(entry.project, itemId) }
            }
        }
    }

    private fun perform(
        entry: ProjectEntry,
        change: (ProjectEntry) -> ProjectEntry?,
        send: suspend () -> Unit,
    ) = changes.perform({ item -> edit(item) { it.change(entry, change) } }, send = send)

    private companion object {
        val AUTOMATION_PAUSE = 5.seconds
    }
}
