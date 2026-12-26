package dev.clomie.octavo.feature.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.listing.VisibleReader
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** 通知の一覧を読み、片付ける */
class InboxViewModel(
    private val api: InboxApi,
    private val clock: Clock = Clock.System,
) : ViewModel() {
    private val mutableState = MutableStateFlow(InboxUiState())
    val state: StateFlow<InboxUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val changes =
        InstantChanges(tasks, api::list) { inbox -> mutableState.update { it.copy(inbox = inbox) } }
    private val details =
        VisibleReader(
            tasks,
            chunkSize = 50,
            read = { ids -> api.details(state.value.present.filter { it.id in ids }) },
            onRead = { loaded -> mutableState.update { it.copy(details = it.details + loaded) } },
        )

    private var lastRead: Instant? = null

    /** 取り消せる間、送るのを待っている */
    private var waiting: Job? = null

    /** [byUser] が false なら、見せている一覧を残したまま、進行を見せずに読み直す。GitHub が求める間隔より短ければ、読まない */
    fun refresh(byUser: Boolean) {
        val isRecent = lastRead?.let { clock.now() - it < POLL_INTERVAL } == true
        if (!byUser && isRecent) return
        tasks.load(isShown = byUser || state.value.inbox == null) {
            changes.reload()
            lastRead = clock.now()
            details.reload()
        }
    }

    fun perform(action: InboxAction) {
        when (action) {
            is InboxAction.Show -> details.show(action.ids)
            is InboxAction.Filter -> mutableState.update { it.copy(filter = action.filter) }
            is InboxAction.MarkRead -> markRead(action.id)
            is InboxAction.Finish -> leave(Leaving(action.id))
            is InboxAction.Unsubscribe -> leave(Leaving(action.id, unsubscribes = true))
            InboxAction.Undo -> undo()
        }
    }

    private fun markRead(id: String) {
        if (state.value.present.none { it.id == id && it.isUnread }) return
        changes.perform({ inbox ->
            inbox.copy(items = inbox.items.map { if (it.id == id) it.copy(isUnread = false) else it })
        }) { api.markRead(id) }
    }

    /** 一覧から消し、取り消せる時間が過ぎたら送る。続けて消したものは、まとめて取り消せる */
    private fun leave(item: Leaving) {
        if (state.value.present.none { it.id == item.id }) return
        mutableState.update { it.copy(leaving = it.leaving + item) }
        waiting?.cancel()
        waiting =
            viewModelScope.launch {
                delay(UNDO_TIME)
                sendLeaving()
            }
    }

    private fun undo() {
        waiting?.cancel()
        mutableState.update { it.copy(leaving = emptyList()) }
    }

    /** 消したものを、取り消せる時間を待たずに送る。画面を離れると取り消せず、アプリが止まることもある */
    fun sendLeaving() {
        val leaving = state.value.leaving
        for (item in leaving) {
            changes.perform({ inbox -> inbox.copy(items = inbox.items.filter { it.id != item.id }) }) {
                if (item.unsubscribes) api.unsubscribe(item.id)
                api.finish(item.id)
            }
        }
        mutableState.update { it.copy(leaving = it.leaving - leaving.toSet()) }
    }

    private companion object {
        /** GitHub が `X-Poll-Interval` で求める間隔 */
        val POLL_INTERVAL = 60.seconds
        val UNDO_TIME = 5.seconds
    }
}

/** 利用者の操作 */
sealed interface InboxAction {
    /** [ids] の行が画面に見えた */
    data class Show(
        val ids: List<String>,
    ) : InboxAction

    data class Filter(
        val filter: InboxFilter,
    ) : InboxAction

    data class MarkRead(
        val id: String,
    ) : InboxAction

    /** 完了にして、一覧から消す */
    data class Finish(
        val id: String,
    ) : InboxAction

    /** 購読をやめて、一覧から消す */
    data class Unsubscribe(
        val id: String,
    ) : InboxAction

    /** 送る前の [Finish] と [Unsubscribe] を取り消す */
    data object Undo : InboxAction
}

/** 一覧から消し、まだ GitHub に送っていない通知 */
data class Leaving(
    val id: String,
    val unsubscribes: Boolean = false,
)

data class InboxFilter(
    val isUnreadOnly: Boolean = false,
    val reason: String? = null,
    val repository: RepositoryRef? = null,
) {
    internal fun shows(item: InboxItem): Boolean =
        (!isUnreadOnly || item.isUnread) &&
            (reason == null || reason == item.reason) &&
            (repository == null || repository == item.subject.repository)
}

data class InboxUiState(
    /** まだ読んでいなければ null */
    val inbox: Inbox? = null,
    /** 通知の [InboxItem.id] ごとの、指すものの状態 */
    val details: Map<String, SubjectDetail> = emptyMap(),
    val leaving: List<Leaving> = emptyList(),
    val filter: InboxFilter = InboxFilter(),
    val progress: Progress = Progress(),
) {
    /** 消したものを除いた、絞る前の一覧 */
    internal val present: List<InboxItem> =
        inbox?.items.orEmpty().filter { item -> leaving.none { it.id == item.id } }

    internal val items: List<InboxItem> get() = present.filter(filter::shows)

    val hasUnread: Boolean get() = present.any { it.isUnread }

    /** 絞り込みに並べる理由。選んだまま 1 件も無くなったものも、外せるように並べる */
    internal val reasons: List<String>
        get() = (present.map { it.reason } + listOfNotNull(filter.reason)).distinct().inReasonOrder()

    internal val repositories: List<RepositoryRef>
        get() =
            (present.map { it.subject.repository } + listOfNotNull(filter.repository))
                .distinct()
                .sortedBy { "$it".lowercase() }
}
