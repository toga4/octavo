package dev.clomie.octavo.feature.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.listing.FilterOwner
import dev.clomie.octavo.core.listing.OwnedRepository
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.listing.RepositoryFilter
import dev.clomie.octavo.core.listing.VisibleReader
import dev.clomie.octavo.core.listing.owners
import dev.clomie.octavo.core.settings.InboxSwipes
import dev.clomie.octavo.core.settings.Triage
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.core.timeline.LatestEvent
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
    private val swipes: JsonFile<InboxSwipes>,
    private val clock: Clock = Clock.System,
) : ViewModel() {
    private val mutableState = MutableStateFlow(InboxUiState(swipes = swipes.state.value))
    val state: StateFlow<InboxUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }
    private val changes =
        InstantChanges(tasks, api::list) { inbox -> mutableState.update { it.copy(inbox = inbox) } }
    private val done =
        PagedReader(tasks, { it.id }, { api.page(it, isDone = true) }, { state.value.done }) { list ->
            mutableState.update { it.copy(done = list ?: UnreadList) }
        }
    private val details =
        VisibleReader(
            tasks,
            chunkSize = 50,
            read = { ids -> api.details(state.value.shown.filter { it.id in ids }) },
            onRead = { loaded -> mutableState.update { it.copy(details = it.details + loaded) } },
        )

    /** [details] より時間がかかるため、別に読み、状態のアイコンを待たせない */
    private val latest =
        VisibleReader(
            tasks,
            chunkSize = 25,
            read = { ids -> api.latest(state.value.shown.filter { it.id in ids }) },
            onRead = { loaded -> mutableState.update { it.copy(latest = it.latest + loaded) } },
        )

    private var lastRead: Instant? = null

    /** 取り消せる間、送るのを待っている */
    private var waiting: Job? = null

    init {
        viewModelScope.launch {
            swipes.state.collect { chosen -> mutableState.update { it.copy(swipes = chosen) } }
        }
    }

    /** [byUser] が false なら、見せている一覧を残したまま、進行を見せずに読み直す。GitHub が求める間隔より短ければ、読まない */
    fun refresh(byUser: Boolean) {
        val isRecent = lastRead?.let { clock.now() - it < POLL_INTERVAL } == true
        if (!byUser && isRecent) return
        tasks.load(isShown = byUser || state.value.inbox == null) {
            changes.reload()
            lastRead = clock.now()
            if (state.value.isDone) done.reload()
            details.reload()
            latest.reload()
        }
    }

    fun perform(action: InboxAction) {
        when (action) {
            is InboxAction.Show -> {
                details.show(action.ids)
                latest.show(action.ids)
            }

            is InboxAction.Filter -> {
                filter(action.filter)
            }

            is InboxAction.Selecting -> {
                mutableState.update { it.select(action) }
            }

            is InboxAction.MarkRead -> {
                markRead(action.ids)
            }

            is InboxAction.Finish -> {
                leave(action.ids.map { Leaving(it) })
            }

            is InboxAction.Unsubscribe -> {
                leave(action.ids.map { Leaving(it, unsubscribes = true) })
            }

            InboxAction.Undo -> {
                undo()
            }

            InboxAction.ReadMore -> {
                done.readMore()
            }
        }
    }

    /** 完了にした通知の一覧は、開くたびに読み直す。取り消せる間のものも並ぶように、待たずに送る */
    private fun filter(filter: InboxFilter) {
        val opensDone = filter.box == InboxBox.Done && !state.value.isDone
        mutableState.update { state ->
            // 選んだリポジトリの通知をすべて片付けても、持ち主のアイコンを見せる
            val repositories = filter.repositories.withOwners(state.shown.map { it.owner })
            state.copy(
                filter = filter.copy(repositories = repositories),
                selected = if (opensDone) emptySet() else state.selected,
            )
        }
        if (opensDone) {
            done.clear()
            sendLeaving()
        }
    }

    private fun markRead(ids: Set<String>) {
        for (item in state.value.present.filter { it.id in ids && it.isUnread }) {
            changes.perform({ inbox ->
                inbox.copy(items = inbox.items.map { if (it.id == item.id) it.copy(isUnread = false) else it })
            }) { api.markRead(item.id) }
        }
        mutableState.update { it.copy(selected = it.selected - ids) }
    }

    /** 一覧から消し、取り消せる時間が過ぎたら送る。続けて消したものは、まとめて取り消せる */
    private fun leave(items: List<Leaving>) {
        val present = state.value.present.mapTo(mutableSetOf()) { it.id }
        val leaving = items.filter { it.id in present }
        if (leaving.isEmpty()) return
        mutableState.update { state ->
            state.copy(leaving = state.leaving + leaving, selected = state.selected - leaving.map { it.id }.toSet())
        }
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
                if (item == leaving.last() && state.value.isDone) tasks.readAlongside(onFailure = {}) { done.reload() }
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

/** [ids] の通知を片付ける操作 */
internal fun Triage.on(ids: Set<String>): InboxAction =
    when (this) {
        Triage.MarkRead -> InboxAction.MarkRead(ids)
        Triage.Finish -> InboxAction.Finish(ids)
        Triage.Unsubscribe -> InboxAction.Unsubscribe(ids)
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
        val ids: Set<String>,
    ) : InboxAction

    /** 完了にして、一覧から消す */
    data class Finish(
        val ids: Set<String>,
    ) : InboxAction

    /** 購読をやめて、一覧から消す */
    data class Unsubscribe(
        val ids: Set<String>,
    ) : InboxAction

    /** 完了にした通知の続きを読む */
    data object ReadMore : InboxAction

    /** 送る前の [Finish] と [Unsubscribe] を取り消す */
    data object Undo : InboxAction

    /** まとめて片付ける通知を選ぶ */
    sealed interface Selecting : InboxAction

    /** 選んでいなければ選び、選んでいれば外す */
    data class Toggle(
        val id: String,
    ) : Selecting

    /** 今の絞り込みで並んでいる通知を、すべて選ぶ */
    data object SelectAll : Selecting

    data object ClearSelection : Selecting
}

/** 一覧から消し、まだ GitHub に送っていない通知 */
data class Leaving(
    val id: String,
    val unsubscribes: Boolean = false,
)

/** 見せる通知の置き場所 */
enum class InboxBox(
    internal val label: String,
) {
    /** 完了にしていない、すべての通知 */
    Inbox("Inbox"),
    Unread("Unread"),

    /** 完了にした通知。GitHub の API には、一覧に戻す方法が無いため、開くことだけができる */
    Done("Done"),
}

data class InboxFilter(
    val box: InboxBox = InboxBox.Inbox,
    val reason: String? = null,
    val repositories: RepositoryFilter = RepositoryFilter(),
) {
    internal fun shows(item: InboxItem): Boolean =
        (box != InboxBox.Unread || item.isUnread) &&
            (reason == null || reason == item.reason) &&
            repositories.shows(item.subject.repository)
}

/** まだ 1 ページも読んでいない一覧。続きを読むと、初めのページから読む */
private val UnreadList = PagedList<InboxItem>(emptyList(), nextPage = 1)

data class InboxUiState(
    /** まだ読んでいなければ null */
    val inbox: Inbox? = null,
    /** 完了にした通知 */
    val done: PagedList<InboxItem> = UnreadList,
    /** 通知の [InboxItem.id] ごとの、指すものの状態 */
    val details: Map<String, SubjectDetail> = emptyMap(),
    /** 通知の [InboxItem.id] ごとの、通知が届くまでに最後に起きたこと */
    val latest: Map<String, LatestEvent> = emptyMap(),
    val leaving: List<Leaving> = emptyList(),
    val filter: InboxFilter = InboxFilter(),
    /** まとめて片付けるために選んだ通知の [InboxItem.id] */
    val selected: Set<String> = emptySet(),
    val swipes: InboxSwipes = InboxSwipes(),
    val progress: Progress = Progress(),
) {
    /** 消したものを除いた、絞る前の一覧 */
    internal val present: List<InboxItem> =
        inbox?.items.orEmpty().filter { item -> leaving.none { it.id == item.id } }

    val isDone: Boolean get() = filter.box == InboxBox.Done

    /** 選んだ置き場所の、理由とリポジトリで絞る前の一覧 */
    internal val shown: List<InboxItem> get() = if (isDone) done.items else present

    internal val items: List<InboxItem> get() = shown.filter(filter::shows)

    val hasUnread: Boolean get() = present.any { it.isUnread }

    /** 選んだ通知。選んだ後に、Web などで片付けたものは含まない */
    internal val selectedItems: List<InboxItem> get() = items.filter { it.id in selected }

    internal fun select(action: InboxAction.Selecting): InboxUiState =
        when (action) {
            is InboxAction.Toggle -> {
                copy(selected = if (action.id in selected) selected - action.id else selected + action.id)
            }

            InboxAction.SelectAll -> {
                copy(selected = items.mapTo(mutableSetOf()) { it.id })
            }

            InboxAction.ClearSelection -> {
                copy(selected = emptySet())
            }
        }

    /** 絞り込みに並べる理由。選んだまま 1 件も無くなったものも、外せるように並べる */
    internal val reasons: List<String>
        get() = (shown.map { it.reason } + listOfNotNull(filter.reason)).distinct().inReasonOrder()

    /** リポジトリで絞る前の一覧。リポジトリを選んだときに残る件数を数える */
    internal val places: List<OwnedRepository>
        get() = shown.filter(filter.copy(repositories = RepositoryFilter())::shows).map { it.place }

    internal val owners: List<FilterOwner> get() = shown.map { it.place }.owners(filter.repositories)
}
