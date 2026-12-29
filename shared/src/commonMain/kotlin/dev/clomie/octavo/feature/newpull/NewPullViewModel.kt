package dev.clomie.octavo.feature.newpull

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * 1 つのブランチから、新しい PR を書いて、GitHub に作る。
 *
 * [opened] は、画面を開いたときに決まっているブランチと文である。文が無ければ、端末に残した書きかけの続きを書く。
 */
class NewPullViewModel(
    opened: PullDraft,
    private val api: NewPullApi,
    peopleApi: PeopleApi,
    private val file: JsonFile<PullDrafts>,
) : ViewModel() {
    private val repository = opened.repository

    val state: StateFlow<NewPullUiState>
        field =
        MutableStateFlow(
            NewPullUiState(
                if (opened.isWritten) opened else opened.continued(file.state.value),
                isDraft = file.state.value.createsDraft,
            ),
        )

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    private val baseFinder =
        ChoiceFinder(viewModelScope, search = { word -> api.branches(repository, word).toChoices() }) { choices ->
            state.update { it.copy(baseChoices = choices) }
        }

    /** 最近 push したブランチを、初めに並べる */
    private val headFinder =
        ChoiceFinder(
            viewModelScope,
            search = { word ->
                val pushed =
                    state.value.pushed
                        .orEmpty()
                        .filter { it.contains(word, ignoreCase = true) }
                (pushed + api.branches(repository, word)).distinct().toChoices()
            },
        ) { choices -> state.update { it.copy(headChoices = choices) } }

    /** まだ作っていない PR には、かかわる人がいない */
    private val people =
        PeopleFinder(
            related = { emptyList() },
            search = { word -> peopleApi.search(repository, word) },
            scope = viewModelScope,
        ) { people -> state.update { it.copy(people = people) } }

    fun perform(action: NewPullAction) {
        when (action) {
            NewPullAction.Load -> load()
            is NewPullAction.FindBases -> baseFinder.find(action.word)
            is NewPullAction.FindHeads -> headFinder.find(action.word)
            is NewPullAction.PickBase -> pick { it.pickBase(action.name) }
            is NewPullAction.PickHead -> pick { it.pickHead(action.name, file.state.value) }
            is NewPullAction.PickTemplate -> change { it.pick(action.template) }
            is NewPullAction.SetDraft -> setDraft(action.isDraft)
            is NewPullAction.Write -> change { it.write(action.title, action.body) }
            is NewPullAction.FindPeople -> people.find(action.word)
            is NewPullAction.Create -> create(action.title.trim(), action.body)
            NewPullAction.Opened -> state.update { it.copy(created = null) }
        }
    }

    private fun pick(transform: (NewPullUiState) -> NewPullUiState) {
        change(transform)
        load()
    }

    /** まだ読んでいないものだけを読む。ブランチを選び直したら、前のブランチの読み込みはやめる */
    private fun load() =
        tasks.reload {
            if (state.value.target == null) {
                val target = api.target(repository)
                change { it.show(target) }
            }
            if (state.value.draft.head == null && state.value.pushed == null) {
                val pushed = api.pushedBranches(repository)
                state.update { it.copy(pushed = pushed) }
                pushed.firstOrNull()?.let { head -> change { it.pickHead(head, file.state.value) } }
            }
            compare()
        }

    private suspend fun compare() {
        val shown = state.value
        val base = shown.base ?: return
        val head = shown.draft.head ?: return
        if (shown.comparison != null) return
        val comparison = api.compare(repository, base, head)
        change { it.show(comparison) }
    }

    /** 画面を閉じても残るように、書きかけが変わるたびに端末に保存する */
    private fun change(transform: (NewPullUiState) -> NewPullUiState) {
        val before = state.value
        val after = transform(before)
        state.value = after
        if (after.draft != before.draft) {
            tasks.runAlongside { file.update { it.replace(before.draft, after.draft) } }
        }
    }

    private fun setDraft(isDraft: Boolean) {
        state.update { it.copy(isDraft = isDraft) }
        tasks.runAlongside { file.update { it.copy(createsDraft = isDraft) } }
    }

    private fun create(
        title: String,
        body: String,
    ) {
        val shown = state.value
        val target = shown.target ?: return
        val pull = NewPull(shown.base ?: return, shown.draft.head ?: return, title, body, shown.isDraft)
        if (title.isEmpty() || !shown.canCreate) return
        tasks.change {
            val ref = api.create(target, pull)
            // 端末から書きかけを消せなくても、同じ PR を 2 つ作らせない
            change { it.finish(ref) }
        }
    }
}

private fun PullDraft.continued(drafts: PullDrafts): PullDraft {
    val saved = drafts.of(repository, head) ?: return this
    return saved.copy(base = base ?: saved.base)
}

private fun List<String>.toChoices() = map { RefChoice(it, isTag = false) }

sealed interface NewPullAction {
    /** 入力欄を開いたか、読めなかった */
    data object Load : NewPullAction

    data class FindBases(
        val word: String,
    ) : NewPullAction

    data class FindHeads(
        val word: String,
    ) : NewPullAction

    data class PickBase(
        val name: String,
    ) : NewPullAction

    data class PickHead(
        val name: String,
    ) : NewPullAction

    data class PickTemplate(
        val template: PullTemplate,
    ) : NewPullAction

    data class SetDraft(
        val isDraft: Boolean,
    ) : NewPullAction

    /** 書きかけの文を変える */
    data class Write(
        val title: String,
        val body: String,
    ) : NewPullAction

    /** 名前が [word] に合う、メンションの候補を探す */
    data class FindPeople(
        val word: String,
    ) : NewPullAction

    data class Create(
        val title: String,
        val body: String,
    ) : NewPullAction

    /** [NewPullUiState.created] の画面を開いた */
    data object Opened : NewPullAction
}

data class NewPullUiState(
    val draft: PullDraft,
    /** Draft として作る */
    val isDraft: Boolean = false,
    /** まだ読んでいなければ null */
    val target: PullTarget? = null,
    /** 利用者が最近 push したブランチ。まだ読んでいなければ null */
    val pushed: List<String>? = null,
    /** 選んでいる 2 つのブランチの違い。まだ読んでいなければ null */
    val comparison: BranchComparison? = null,
    /** 選んでいる雛形 */
    val template: PullTemplate? = null,
    /** アプリが文を入れ替えた回数。増えたら、入力欄の文を入れ替える */
    val replaceCount: Int = 0,
    val baseChoices: Choices<RefChoice> = Choices(),
    val headChoices: Choices<RefChoice> = Choices(),
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
    val progress: Progress = Progress(),
    /** 作った PR。その画面を開くまで残す */
    val created: PullRequestRef? = null,
) {
    /** 取り込む先のブランチ。既定のブランチを読むまでは null */
    val base: String? get() = draft.base ?: target?.defaultBranch

    val title: String get() = draft.title ?: suggestedTitle

    val body: String get() = draft.body ?: suggestedBody

    val canCreate: Boolean get() = comparison?.canCreate == true && !progress.isChanging && created == null

    /** GitHub の Web と同じく、コミットが 1 つならその題名を、2 つ以上ならブランチの名前を使う */
    private val suggestedTitle: String
        get() {
            val message = comparison?.message
            return when {
                comparison == null -> {
                    ""
                }

                message != null -> {
                    message.lineSequence().first()
                }

                else -> {
                    draft.head
                        .orEmpty()
                        .replace(WordBreak, " ")
                        .replaceFirstChar(Char::uppercaseChar)
                }
            }
        }

    private val suggestedBody: String
        get() {
            val message =
                comparison
                    ?.message
                    ?.substringAfter('\n', "")
                    .orEmpty()
                    .trim()
            return listOf(message, template?.body.orEmpty()).filter { it.isNotBlank() }.joinToString("\n\n")
        }

    internal fun show(target: PullTarget): NewPullUiState =
        replaceText(copy(target = target, template = target.templates.find { it.isDefault }))

    internal fun show(comparison: BranchComparison): NewPullUiState = replaceText(copy(comparison = comparison))

    internal fun pick(template: PullTemplate): NewPullUiState =
        replaceText(copy(template = template, draft = draft.copy(body = null)))

    internal fun pickBase(name: String): NewPullUiState =
        if (name == base) this else replaceText(copy(draft = draft.copy(base = name), comparison = null))

    /** 書いた文は、選び直したブランチへ持っていく。書いていなければ、そのブランチの [drafts] の続きを書く */
    internal fun pickHead(
        name: String,
        drafts: PullDrafts,
    ): NewPullUiState {
        if (name == draft.head) return this
        val moved = draft.copy(head = name)
        return replaceText(copy(draft = if (draft.isWritten) moved else moved.continued(drafts), comparison = null))
    }

    /** アプリが作った文のままなら残さず、選ぶブランチと雛形に合わせて作り直す */
    internal fun write(
        title: String,
        body: String,
    ): NewPullUiState =
        copy(
            draft =
                draft.copy(
                    title = title.takeIf { it.isNotBlank() && it != suggestedTitle },
                    body = body.takeIf { it.isNotBlank() && it != suggestedBody },
                ),
        )

    /** [ref] を作り終えた */
    internal fun finish(ref: PullRequestRef): NewPullUiState =
        replaceText(copy(draft = draft.copy(title = null, body = null), created = ref))

    private fun replaceText(next: NewPullUiState): NewPullUiState =
        if (next.title == title && next.body == body) next else next.copy(replaceCount = replaceCount + 1)

    private companion object {
        val WordBreak = Regex("[-_]+")
    }
}
