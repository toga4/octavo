package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.listing.CursorPages
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.listing.PagedReader
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.settings.ActivityOrder
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.core.timeline.TimelineApi
import dev.clomie.octavo.core.timeline.TimelineEntry

/** Issue の、読んだ所までのコメントと出来事 */
data class IssueTimeline(
    val order: ActivityOrder = ActivityOrder.NewestFirst,
    /** [order] の順。まだ読んでいなければ null */
    val list: PagedList<TimelineEntry<Post>>? = null,
    /** 畳んだために見せないコメントも含む、GitHub の数 */
    internal val totalCount: Int? = null,
    /** 読めない出来事があったときの、GitHub の説明 */
    val error: String? = null,
) {
    /** 読んだコメント */
    val comments: List<Post> = list?.items.orEmpty().mapNotNull { (it as? TimelineEntry.Said)?.post }

    /** 最後まで読んだら、見せている数にする */
    val commentCount: Int? get() = if (list != null && list.nextPage == null) comments.size else totalCount

    /** いちばん新しいコメント。そこまで読んでいなければ null */
    val newestComment: Post?
        get() =
            when {
                order == ActivityOrder.NewestFirst -> comments.firstOrNull()
                list?.nextPage == null -> comments.lastOrNull()
                else -> null
            }
}

/** [IssueTimeline] を少しずつ読み、変わるたびに [onShow] に渡す */
internal class IssueTimelineReader(
    private val ref: IssueRef,
    private val api: TimelineApi,
    tasks: TaskRunner,
    order: ActivityOrder,
    private val onShow: (IssueTimeline) -> Unit,
) {
    private var timeline = IssueTimeline(order)

    /** 並び順ごとに作り直す。前の並び順の続きを読んでいる途中でも、続きの位置が混ざらない */
    private var pages = pagesOf(order)
    private val reader: PagedReader<TimelineEntry<Post>> =
        PagedReader(
            tasks,
            key = { it.id },
            load = { number -> pages.page(number) },
            shown = { changes.loaded },
            onShow = { list -> changes.receive(list) },
        )
    private val changes: InstantChanges<PagedList<TimelineEntry<Post>>> =
        InstantChanges(tasks, load = { reader.readShown() }) { list -> show { it.copy(list = list) } }

    /** 利用者が頼んだために、先頭から読み直す */
    suspend fun restart() = reader.reload(keepsRest = false)

    /** 前に読んだ後に増えたものを読む。古い順では、最後まで見せていたときと、[toEnd] が true のときだけ読む */
    suspend fun readNew(toEnd: Boolean = false) {
        val list = timeline.list
        when {
            list == null || timeline.order == ActivityOrder.NewestFirst -> reader.reload()
            toEnd || list.nextPage == null -> reader.readToEnd()
        }
    }

    /** 見せている所を、すべて読み直す */
    suspend fun readAgain() = changes.reload()

    fun readMore() = reader.readMore()

    /** 並べ替える。すべて読んでいれば、読み直すのを待たずに見せる。順が変わらなければ false を返す */
    fun arrange(order: ActivityOrder): Boolean {
        if (order == timeline.order) return false
        val all = changes.loaded?.takeIf { it.nextPage == null }
        pages = pagesOf(order)
        show { it.copy(order = order, list = null) }
        reader.clear()
        if (all != null) changes.receive(PagedList(all.items.asReversed(), nextPage = null))
        return true
    }

    /** [id] のコメントを、GitHub の応答を待たずに変える */
    fun changeComment(
        id: String,
        change: (Post) -> Post,
        send: suspend () -> Unit,
    ) = changes.perform({ list ->
        list.copy(
            items =
                list.items.map {
                    if (it is TimelineEntry.Said && it.id == id) TimelineEntry.Said(change(it.post)) else it
                },
        )
    }, send = send)

    private fun pagesOf(order: ActivityOrder) =
        CursorPages { after ->
            val page = api.page(ref, order, after)
            // 並べ替える前に始めた読み込みが、後から終わることがある
            if (order == timeline.order) {
                // 続きを読んでも、前のページの失敗は消さない
                val error = page.error ?: timeline.error.takeIf { after != null }
                show { it.copy(totalCount = page.commentCount, error = error) }
            }
            page.entries
        }

    private fun show(change: (IssueTimeline) -> IssueTimeline) {
        timeline = change(timeline)
        onShow(timeline)
    }
}

internal val TimelineEntry<Post>.id: String
    get() =
        when (this) {
            is TimelineEntry.Happened -> activity.id
            is TimelineEntry.Said -> post.id
        }

/** 本文か、コメントの ID */
internal val Post.id: String get() = reactions.subjectId
