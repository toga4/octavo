package dev.clomie.octavo.feature.issues

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.pick.Choice
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 新しい Issue を書いて、GitHub に作る */
class NewIssueViewModel(
    private val api: NewIssueApi,
    private val peopleApi: PeopleApi,
    private val slot: DraftSlot,
) : ViewModel() {
    /** この画面が最後に読んだか書いた、端末の書きかけ */
    private var known = slot.draft
    private val mutableState =
        MutableStateFlow(NewIssueUiState(known, canChangeRepository = slot.canChangeRepository))
    val state: StateFlow<NewIssueUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    private val repositoryFinder =
        ChoiceFinder(viewModelScope, search = { api.repositories().map(::RepositoryChoice) }) { choices ->
            mutableState.update { it.copy(repositoryChoices = choices) }
        }

    private var peopleFinder = known.repository?.let(::finderIn)

    /** まだ作っていない Issue には、かかわる人がいない */
    private fun finderIn(repository: RepositoryRef) =
        PeopleFinder(
            related = { emptyList() },
            search = { word -> peopleApi.search(repository, word) },
            scope = viewModelScope,
        ) { people -> mutableState.update { it.copy(people = people) } }

    fun perform(action: NewIssueAction) {
        when (action) {
            NewIssueAction.Open -> open()
            NewIssueAction.FindRepositories -> repositoryFinder.find(word = "")
            is NewIssueAction.PickRepository -> pickRepository(action.repository)
            is NewIssueAction.PickTemplate -> change { it.pick(action.template) }
            is NewIssueAction.Write -> change { it.write(action.title, action.body) }
            is NewIssueAction.FindPeople -> peopleFinder?.find(action.word)
            is NewIssueAction.Create -> create(action.title.trim(), action.body)
            NewIssueAction.Opened -> mutableState.update { it.copy(created = null) }
        }
    }

    private fun open() {
        // 同じリポジトリの画面が重なっていると、別の画面が書きかけを変えるか、Issue を作り終えていることがある
        val saved = slot.draft
        if (saved != known) {
            known = saved
            mutableState.update { it.follow(saved) }
        }
        if (state.value.templates == null) loadTemplates()
    }

    private fun loadTemplates() {
        val repository = state.value.draft.repository ?: return
        // リポジトリを選び直したら、前のリポジトリの読み込みはやめる
        tasks.reload {
            val templates = api.templates(repository)
            change { it.show(templates) }
        }
    }

    private fun pickRepository(repository: RepositoryRef) {
        if (repository == state.value.draft.repository) return
        change { it.pick(repository) }
        peopleFinder = finderIn(repository)
        loadTemplates()
    }

    /** 画面を閉じても残るように、書きかけが変わるたびに端末に保存する */
    private fun change(transform: (NewIssueUiState) -> NewIssueUiState) {
        val before = state.value
        val after = transform(before)
        mutableState.value = after
        if (after.draft != before.draft) {
            tasks.runAlongside {
                slot.save(after.draft)
                known = after.draft
            }
        }
    }

    private fun create(
        title: String,
        body: String,
    ) {
        val current = state.value
        val repository = current.draft.repository ?: return
        if (title.isEmpty() || !current.canCreate) return
        tasks.change {
            val ref = api.create(repository, current.template, title, body)
            // 端末から書きかけを消せなくても、同じ Issue を 2 つ作らせない
            change { it.finish(ref) }
        }
    }
}

sealed interface NewIssueAction {
    /** 入力欄を開いた。前に選んだリポジトリの雛形を読む */
    data object Open : NewIssueAction

    /** 選べるリポジトリを読む */
    data object FindRepositories : NewIssueAction

    data class PickRepository(
        val repository: RepositoryRef,
    ) : NewIssueAction

    data class PickTemplate(
        val template: IssueTemplate,
    ) : NewIssueAction

    /** 書きかけの文を変える */
    data class Write(
        val title: String,
        val body: String,
    ) : NewIssueAction

    /** 名前が [word] に合う、メンションの候補を探す */
    data class FindPeople(
        val word: String,
    ) : NewIssueAction

    data class Create(
        val title: String,
        val body: String,
    ) : NewIssueAction

    /** [NewIssueUiState.created] の画面を開いた */
    data object Opened : NewIssueAction
}

/** リポジトリを選ぶ一覧の項目 */
data class RepositoryChoice(
    val repository: RepositoryRef,
) : Choice {
    override val key: String get() = "$repository"

    override fun matches(word: String): Boolean = key.contains(word, ignoreCase = true)
}

data class NewIssueUiState(
    val draft: IssueDraft = IssueDraft(),
    /** 作るリポジトリを選び直せる */
    val canChangeRepository: Boolean = true,
    /** 選べる雛形。選んだリポジトリの雛形を、まだ読んでいなければ null */
    val templates: List<IssueTemplate>? = null,
    /** 雛形を選んだときのように、利用者が書いたのではなく、アプリが文を入れ替えた回数。増えたら、入力欄の文を入れ替える */
    val replaceCount: Int = 0,
    val repositoryChoices: Choices<RepositoryChoice> = Choices(),
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
    val progress: Progress = Progress(),
    /** 作った Issue。その画面を開くまで残す */
    val created: IssueRef? = null,
) {
    val template: IssueTemplate
        get() = templates.orEmpty().find { it.name == draft.template } ?: IssueTemplate.Blank

    val body: String get() = draft.written ?: template.body

    /** 雛形を読む前に作ると、雛形が決めるラベルと担当者が付かない */
    val canCreate: Boolean get() = templates != null && !progress.isChanging && created == null

    internal fun write(
        title: String,
        body: String,
    ): NewIssueUiState {
        // 雛形のままの文と、すべて消した文は残さず、次に開いたときに雛形から始める
        val isWritten = body.isNotBlank() && body != template.body
        val bodies = if (isWritten) draft.bodies + (draft.template to body) else draft.bodies - draft.template
        return copy(draft = draft.copy(title = title, bodies = bodies))
    }

    /** 別の画面が変えた書きかけに合わせる */
    internal fun follow(saved: IssueDraft): NewIssueUiState = copy(draft = saved, replaceCount = replaceCount + 1)

    internal fun pick(template: IssueTemplate): NewIssueUiState =
        replaceText(copy(draft = draft.copy(template = template.name)))

    /** リポジトリを選び直す。書いた本文は、新しいリポジトリへ持っていく */
    internal fun pick(repository: RepositoryRef): NewIssueUiState {
        val written = draft.bodies.filterKeys { it == draft.template }
        return replaceText(
            copy(
                draft =
                    draft
                        .copy(repository, bodies = written, template = if (written.isEmpty()) "" else draft.template),
                templates = null,
            ),
        )
    }

    /** 読んだ雛形を選べるようにする。まだ本文を書いていなければ、初めの雛形を選んでおく */
    internal fun show(templates: List<IssueTemplate>): NewIssueUiState {
        val written = draft.written
        val isKnown = templates.any { it.name == draft.template }
        val next =
            when {
                written == null && (draft.template.isEmpty() || !isKnown) -> {
                    draft
                        .copy(template = templates.first().name)
                }

                written == null || isKnown -> {
                    draft
                }

                // 書いていた雛形が無い
                else -> {
                    draft.copy(template = "", bodies = mapOf("" to written))
                }
            }
        return replaceText(copy(draft = next, templates = templates))
    }

    /** [ref] を作り終えた。続けて作れるように、リポジトリと雛形は残す */
    internal fun finish(ref: IssueRef): NewIssueUiState =
        replaceText(copy(draft = IssueDraft(draft.repository, template = draft.template), created = ref))

    /** [next] に変える。題名は、利用者が書いていなければ、新しい雛形の題名にする */
    private fun replaceText(next: NewIssueUiState): NewIssueUiState {
        val isWritten = next.draft.title.isNotBlank() && next.draft.title != template.title
        val changed = if (isWritten) next else next.copy(draft = next.draft.copy(title = next.template.title))
        val isSame = changed.draft.title == draft.title && changed.body == body
        return if (isSame) changed else changed.copy(replaceCount = replaceCount + 1)
    }
}
