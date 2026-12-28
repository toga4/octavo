package dev.clomie.octavo.core.project

import dev.clomie.octavo.core.github.TrackedRef
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.InstantChanges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** PR か Issue が入っている Project での操作 */
sealed interface ItemProjectsAction {
    /** 題名が [word] に合う、入れる Project の候補を探す */
    data class Find(
        val word: String,
    ) : ItemProjectsAction

    data class Add(
        val project: ProjectTarget,
    ) : ItemProjectsAction

    data class Change(
        val action: EntryAction,
    ) : ItemProjectsAction
}

/** 画面が見せている PR か Issue の [ItemProjects] を変える */
class ItemProjectsEditor<T : Any>(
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
    private val entries =
        EntryEditor(api, changes) { item, entry, change -> edit(item) { it.change(entry, change) } }

    /** [contentId] は、PR か Issue の ID である */
    fun perform(
        contentId: String,
        action: ItemProjectsAction,
    ) = when (action) {
        is ItemProjectsAction.Find -> finder.find(action.word)
        is ItemProjectsAction.Add -> add(contentId, action.project)
        is ItemProjectsAction.Change -> entries.perform(action.action)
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
                delay(AutomationPause)
                refresh()
            }
    }
}
