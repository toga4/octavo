package dev.clomie.octavo.feature.discussions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.discussion.DiscussionCategory
import dev.clomie.octavo.core.github.DiscussionRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** [repository] に新しい Discussion を書いて、GitHub に作る */
class NewDiscussionViewModel(
    private val repository: RepositoryRef,
    private val api: NewDiscussionApi,
    peopleApi: PeopleApi,
    private val file: JsonFile<DiscussionDrafts>,
) : ViewModel() {
    /** この画面が最後に読んだか書いた、端末の書きかけ */
    private var known = file.state.value.of(repository)

    private val mutableState = MutableStateFlow(NewDiscussionUiState(known))
    val state: StateFlow<NewDiscussionUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** まだ作っていない Discussion には、かかわる人がいない */
    private val people =
        PeopleFinder(
            related = { emptyList() },
            search = { word -> peopleApi.search(repository, word) },
            scope = viewModelScope,
        ) { people -> mutableState.update { it.copy(people = people) } }

    fun perform(action: NewDiscussionAction) {
        when (action) {
            NewDiscussionAction.Open -> open()
            is NewDiscussionAction.PickCategory -> change { it.pick(action.category) }
            is NewDiscussionAction.Write -> change { it.write(action.title, action.body) }
            is NewDiscussionAction.FindPeople -> people.find(action.word)
            is NewDiscussionAction.Create -> create(action.title.trim(), action.body)
            NewDiscussionAction.Opened -> mutableState.update { it.copy(created = null) }
        }
    }

    private fun open() {
        // 同じリポジトリの画面が重なっていると、別の画面が書きかけを変えるか、作り終えていることがある
        val saved = file.state.value.of(repository)
        if (saved != known) {
            known = saved
            mutableState.update { it.replace(saved) }
        }
        if (state.value.categories == null) {
            tasks.load(isShown = false) {
                val categories = api.categories(repository)
                mutableState.update { it.copy(categories = categories) }
            }
        }
    }

    /** 画面を閉じても残るように、書きかけが変わるたびに端末に保存する */
    private fun change(transform: (NewDiscussionUiState) -> NewDiscussionUiState) {
        val before = state.value
        val after = transform(before)
        mutableState.value = after
        if (after.draft != before.draft) {
            tasks.runAlongside {
                file.update { it.put(after.draft) }
                known = after.draft
            }
        }
    }

    private fun create(
        title: String,
        body: String,
    ) {
        val category = state.value.category ?: return
        if (title.isEmpty() || !state.value.canCreate) return
        tasks.change {
            val ref = api.create(repository, category, title, body)
            // 端末から書きかけを消せなくても、同じ Discussion を 2 つ作らせない
            change { it.finish(ref) }
        }
    }
}

sealed interface NewDiscussionAction {
    /** 入力欄を開いた */
    data object Open : NewDiscussionAction

    data class PickCategory(
        val category: DiscussionCategory,
    ) : NewDiscussionAction

    /** 書きかけの文を変える */
    data class Write(
        val title: String,
        val body: String,
    ) : NewDiscussionAction

    /** 名前が [word] に合う、メンションの候補を探す */
    data class FindPeople(
        val word: String,
    ) : NewDiscussionAction

    data class Create(
        val title: String,
        val body: String,
    ) : NewDiscussionAction

    /** [NewDiscussionUiState.created] の画面を開いた */
    data object Opened : NewDiscussionAction
}

data class NewDiscussionUiState(
    val draft: DiscussionDraft,
    /** 選べるカテゴリ。まだ読んでいなければ null */
    val categories: List<DiscussionCategory>? = null,
    /** アプリが文を入れ替えた回数。増えたら、入力欄の文を入れ替える */
    val replaceCount: Int = 0,
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
    val progress: Progress = Progress(),
    /** 作った Discussion。その画面を開くまで残す */
    val created: DiscussionRef? = null,
) {
    /** 選んだカテゴリ。違うカテゴリに作らないように、選ぶまでは null にする */
    val category: DiscussionCategory? get() = categories?.find { it.id == draft.category }

    /** GitHub は、本文の無い Discussion を断る */
    val canCreate: Boolean
        get() = category != null && draft.body.isNotBlank() && !progress.isChanging && created == null

    internal fun write(
        title: String,
        body: String,
    ): NewDiscussionUiState = copy(draft = draft.copy(title = title, body = body))

    internal fun pick(category: DiscussionCategory): NewDiscussionUiState =
        copy(draft = draft.copy(category = category.id))

    /** 入力欄の文も [next] に入れ替える */
    internal fun replace(next: DiscussionDraft): NewDiscussionUiState =
        copy(draft = next, replaceCount = replaceCount + 1)

    /** [ref] を作り終えた */
    internal fun finish(ref: DiscussionRef): NewDiscussionUiState =
        replace(DiscussionDraft(draft.repository, category = draft.category)).copy(created = ref)
}
