package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.Nodes
import dev.clomie.octavo.core.listing.ArrangedReader
import dev.clomie.octavo.core.listing.PagedList
import dev.clomie.octavo.core.post.Post
import dev.clomie.octavo.core.settings.ActivityOrder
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
    private val reader =
        ArrangedReader(tasks, order, key = { it.id }, ::load) { shown ->
            show { it.copy(order = shown.order, list = shown.list) }
        }

    suspend fun restart() = reader.restart()

    suspend fun readNew(toEnd: Boolean = false) = reader.readNew(toEnd)

    suspend fun readAgain() = reader.readAgain()

    fun readMore() = reader.readMore()

    fun arrange(order: ActivityOrder): Boolean = reader.arrange(order)

    /** [id] のコメントを、GitHub の応答を待たずに変える。[change] が null を返したら除く */
    fun changeComment(
        id: String,
        change: (Post) -> Post?,
        send: suspend () -> Unit,
    ) = reader.change({ if (it is TimelineEntry.Said && it.id == id) change(it.post)?.toEntry() else it }, send)

    private suspend fun load(
        order: ActivityOrder,
        after: String?,
    ): Nodes<TimelineEntry<Post>> {
        val page = api.page(ref, order, after)
        // 並べ替える前に始めた読み込みが、後から終わることがある
        if (order == timeline.order) {
            // 続きを読んでも、前のページの失敗は消さない
            val error = page.error ?: timeline.error.takeIf { after != null }
            show { it.copy(totalCount = page.commentCount, error = error) }
        }
        return page.entries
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

private fun Post.toEntry(): TimelineEntry<Post> = TimelineEntry.Said(this)
