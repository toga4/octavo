package dev.clomie.octavo.core.listing

import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.github.Actor
import dev.clomie.octavo.core.github.FoundPage
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.github.SEARCH_LIMIT
import dev.clomie.octavo.core.label.Label
import dev.clomie.octavo.core.pick.ActorChoice
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.query.QueryFinder
import dev.clomie.octavo.core.query.QueryScope
import dev.clomie.octavo.core.query.QueryTarget
import dev.clomie.octavo.core.query.RemoteValues
import dev.clomie.octavo.core.query.Suggestion
import dev.clomie.octavo.core.task.SharedRead
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** リポジトリの PR・Issue・Discussion を絞った一覧 */
data class ItemListing<T>(
    val filter: ItemFilter = ItemFilter(),
    /** まだ読んでいないか、絞り込みを変えて読み直していれば null */
    val list: PagedList<T>? = null,
    val people: Choices<ActorChoice> = Choices(),
    val labels: Choices<Label> = Choices(),
    val categories: Choices<DiscussionCategory> = Choices(),
    /** 言葉の欄に書ける条件が決まる、一覧の種類と場所 */
    val scope: QueryScope = QueryScope(QueryTarget.Pulls),
    /** 言葉の欄に書いている条件の、値の候補 */
    val values: Map<RemoteValues, List<Suggestion>> = emptyMap(),
    /** 条件に合う数 */
    val total: Int = 0,
    /** 読めないものがあったときの、GitHub の説明 */
    val error: String? = null,
) {
    /** GitHub が検索で返す分をすべて読み、まだ残りがある */
    internal val isCut: Boolean get() = list != null && list.nextPage == null && total > SEARCH_LIMIT
}

/** 一覧を絞る操作と、画面に出た行の通知 */
sealed interface ListingAction {
    data class Filter(
        val filter: ItemFilter,
    ) : ListingAction

    /** 絞り込みに使う人の候補を探す */
    data class FindPeople(
        val word: String,
    ) : ListingAction

    /** 絞り込みに使うラベルの候補を探す */
    data class FindLabels(
        val word: String,
    ) : ListingAction

    /** 絞り込みに使うカテゴリの候補を探す */
    data class FindCategories(
        val word: String,
    ) : ListingAction

    /** 名前が [word] に合う、条件の値の候補を探す */
    data class FindValues(
        val values: RemoteValues,
        val word: String,
    ) : ListingAction

    /** [ids] の行が画面に見えた */
    data class Show(
        val ids: List<String>,
    ) : ListingAction

    /** 一覧の最後が画面に入った */
    data object ReadMore : ListingAction
}

/** [repository] の PR・Issue・Discussion を条件で絞り、[find] で続きまで読む */
class ItemLister<T : ListedItem>(
    private val repository: RepositoryRef,
    private val kind: ItemKind,
    api: ItemFilterApi,
    private val tasks: TaskRunner,
    private val scope: CoroutineScope,
    private val source: ItemSource<T>,
    /** 初めに絞る条件 */
    filter: ItemFilter = ItemFilter(),
) {
    private var listing = ItemListing<T>(filter, scope = QueryScope(kind.target, repository))

    /** 今の一覧を読んだ検索の文。言葉を打っている間は、[ItemListing.filter] より古い */
    private var applied = filter.toQuery(repository, kind)

    /** 続きの位置は、検索の文ごとに違う */
    private var pages = pagesOf(applied)
    private val reader =
        PagedReader(
            tasks,
            key = { it.id },
            load = { page -> pages.page(page) },
            shown = { listing.list },
            onShow = { list -> change { it.copy(list = list) } },
        )
    private val people =
        ChoiceFinder(
            scope,
            search = { word -> (api.people(repository, word) + seenAuthors(word)).distinctBy { it.key } },
            onShow = { found -> change { it.copy(people = found) } },
        )
    private val allLabels = SharedRead(scope) { api.labels(repository) }
    private val labels =
        ChoiceFinder(
            scope,
            search = { word -> allLabels.get().filter { it.matches(word) } },
            onShow = { found -> change { it.copy(labels = found) } },
        )
    private val allCategories = SharedRead(scope) { api.categories(repository) }
    private val categories =
        ChoiceFinder(
            scope,
            search = { word -> allCategories.get().filter { it.matches(word) } },
            onShow = { found -> change { it.copy(categories = found) } },
        )

    private val values = QueryFinder(api.values, scope) { found -> change { it.copy(values = found) } }
    private var typing: Job? = null

    init {
        // 読み終える前から、初めに絞る条件を画面に見せる
        source.onChange(listing)
    }

    /** 先頭から読み直す */
    suspend fun reload() = reader.reload()

    fun perform(action: ListingAction) {
        when (action) {
            is ListingAction.Filter -> filter(action.filter)
            is ListingAction.FindPeople -> people.find(action.word)
            is ListingAction.FindLabels -> labels.find(action.word)
            is ListingAction.FindCategories -> categories.find(action.word)
            is ListingAction.FindValues -> values.find(action.values, repository, action.word)
            is ListingAction.Show -> source.onVisible(action.ids)
            ListingAction.ReadMore -> reader.readMore()
        }
    }

    private fun filter(next: ItemFilter) {
        val before = listing.filter
        if (next == before) return
        change { it.copy(filter = next) }
        typing?.cancel()
        // 1 文字ごとに読まず、入力が止まってから読む
        val isTyping = next == before.copy(words = next.words)
        if (!isTyping) return restart(next)
        typing =
            scope.launch {
                delay(TYPING_PAUSE)
                restart(next)
            }
    }

    private fun restart(filter: ItemFilter) {
        val query = filter.toQuery(repository, kind)
        // 書きかけの条件を足しただけなら、同じものを読み直さない
        if (query == applied) return
        applied = query
        pages = pagesOf(query)
        reader.clear()
        tasks.reload(reader::reload)
    }

    private fun pagesOf(query: String) =
        CursorPages { after ->
            val found = source.find(query, after)
            // 条件を変える前に始めた読み込みが、後から終わることがある
            if (query == applied) {
                // 続きを読んでも、前のページの失敗は消さない
                change { it.copy(total = found.total, error = found.error ?: it.error.takeIf { after != null }) }
            }
            found.nodes
        }

    /** 読んだものの作者。GitHub の検索が返さない bot を選べるようにする */
    private fun seenAuthors(word: String): List<ActorChoice> =
        listing.list
            ?.items
            .orEmpty()
            .map { ActorChoice(source.authorOf(it)) }
            .filter { it.matches(word) }

    private fun change(transform: (ItemListing<T>) -> ItemListing<T>) {
        listing = transform(listing)
        source.onChange(listing)
    }

    private companion object {
        val TYPING_PAUSE = 400.milliseconds
    }
}

/** [ItemLister] が読むもの */
interface ItemSource<T> {
    /** 検索の [query] に合うもののうち、[after] の次のページ */
    suspend fun find(
        query: String,
        after: String?,
    ): FoundPage<T>

    fun authorOf(item: T): Actor

    fun onVisible(ids: List<String>)

    fun onChange(listing: ItemListing<T>)
}
