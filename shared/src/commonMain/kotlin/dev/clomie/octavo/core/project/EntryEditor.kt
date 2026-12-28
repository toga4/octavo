package dev.clomie.octavo.core.project

import dev.clomie.octavo.core.field.Field
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.task.InstantChanges
import kotlin.time.Duration.Companion.seconds

/** Project に入っている [entry] を変える操作 */
sealed interface EntryAction {
    val entry: ProjectEntry

    /** null なら外す */
    data class SetField(
        override val entry: ProjectEntry,
        val field: Field,
        val value: FieldValue?,
    ) : EntryAction

    data class SetArchived(
        override val entry: ProjectEntry,
        val isOn: Boolean,
    ) : EntryAction

    data class Remove(
        override val entry: ProjectEntry,
    ) : EntryAction
}

/** 画面が見せている [ProjectEntry] を変える */
class EntryEditor<T : Any>(
    private val api: ProjectItemApi,
    private val changes: InstantChanges<T>,
    /** 画面の内容のうち、渡した [ProjectEntry] だけを変えたものを返す。変えた結果が null なら、画面から外す */
    private val edit: (T, ProjectEntry, (ProjectEntry) -> ProjectEntry?) -> T,
) {
    fun perform(action: EntryAction) {
        val entry = action.entry
        // 足している途中のものは、まだ変えられない
        val id = entry.id ?: return
        when (action) {
            is EntryAction.SetField -> {
                val definition = entry.definitions.find { it.id == action.field.id } ?: return
                change(entry, { it.set(action.field, action.value) }) {
                    api.setField(entry.project, id, definition, action.value)
                }
            }

            is EntryAction.SetArchived -> {
                change(entry, { it.copy(isArchived = action.isOn) }) {
                    api.setArchived(entry.project, id, action.isOn)
                }
            }

            is EntryAction.Remove -> {
                change(entry, { null }) { api.remove(entry.project, id) }
            }
        }
    }

    private fun change(
        entry: ProjectEntry,
        change: (ProjectEntry) -> ProjectEntry?,
        send: suspend () -> Unit,
    ) = changes.perform({ edit(it, entry, change) }, send = send)
}

/** Project の自動の設定が、足した項目に初めの Status を付けるまでの時間 */
internal val AutomationPause = 5.seconds
