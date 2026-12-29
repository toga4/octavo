package dev.clomie.octavo.feature.releaseeditor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.code.RefChoice
import dev.clomie.octavo.core.github.ReleaseRef
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.mention.PeopleApi
import dev.clomie.octavo.core.mention.PeopleFinder
import dev.clomie.octavo.core.mention.Person
import dev.clomie.octavo.core.pick.ChoiceFinder
import dev.clomie.octavo.core.pick.Choices
import dev.clomie.octavo.core.release.PreviousTags
import dev.clomie.octavo.core.release.ReleaseChangesApi
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** 書き始める Release */
data class ReleaseSubject(
    val repository: RepositoryRef,
    /** GitHub にある Release の番号。新しく作るなら null */
    val id: Long? = null,
    /** 新しく作るときに、初めから書いておく内容。[id] があれば、GitHub から読み終えるまで見せる内容 */
    val text: ReleaseText? = null,
)

/** 新しい Release を書くか、GitHub にある Release を書き換える */
class ReleaseEditorViewModel(
    private val subject: ReleaseSubject,
    private val api: ReleaseEditorApi,
    private val changesApi: ReleaseChangesApi,
    peopleApi: PeopleApi,
    private val file: JsonFile<ReleaseDrafts>,
) : ViewModel() {
    private val repository = subject.repository

    val state: StateFlow<ReleaseEditorUiState>
        field = MutableStateFlow(opened())

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    /** 書いた名前のタグが無ければ、その名前で新しく作れるようにする */
    private val tagFinder =
        ChoiceFinder(
            viewModelScope,
            search = { word ->
                val name = word.trim()
                val tags = api.tags(repository, name).map { TagChoice(it) }
                val isNew = name.isNotEmpty() && tags.none { it.name == name }
                tags + listOfNotNull(TagChoice(name, isNew = true).takeIf { isNew })
            },
        ) { choices -> state.update { it.copy(tagChoices = choices) } }

    private val targetFinder =
        ChoiceFinder(
            viewModelScope,
            search = { word -> api.branches(repository, word).map { RefChoice(it, isTag = false) } },
        ) { choices -> state.update { it.copy(targetChoices = choices) } }

    private val people =
        PeopleFinder(
            related = { emptyList() },
            search = { word -> peopleApi.search(repository, word) },
            scope = viewModelScope,
        ) { people -> state.update { it.copy(people = people) } }

    fun perform(action: ReleaseEditorAction) {
        when (action) {
            ReleaseEditorAction.Load -> load()
            is ReleaseEditorAction.Write -> change { it.write(action.title, action.body) }
            is ReleaseEditorAction.FindPeople -> people.find(action.word)
            is ReleaseEditorAction.SetDraft -> state.update { it.copy(staysDraft = action.isDraft) }
            is ReleaseEditorAction.Save -> save(action.title, action.body)
            ReleaseEditorAction.Discard -> change { it.copy(text = it.original ?: it.text) }
            ReleaseEditorAction.Opened -> state.update { it.copy(saved = null) }
            is ReleaseTagAction -> perform(action)
        }
    }

    private fun perform(action: ReleaseTagAction) {
        when (action) {
            is ReleaseTagAction.FindTags -> tagFinder.find(action.word)
            is ReleaseTagAction.PickTag -> change { it.pick(action.tag) }
            is ReleaseTagAction.FindTargets -> targetFinder.find(action.word)
            is ReleaseTagAction.PickTarget -> change { it.pickTarget(action.name) }
            is ReleaseTagAction.SetLabel -> change { it.copy(text = it.text.copy(label = action.label)) }
            ReleaseTagAction.WriteNotes -> writeNotes()
        }
    }

    /** 新しく作る Release は、GitHub から読むのを待たずに書ける */
    private fun opened(): ReleaseEditorUiState {
        val opened = ReleaseEditorUiState(subject.repository, subject.id, text = subject.text ?: ReleaseText())
        if (subject.id != null) return opened
        val original = ReleaseText()
        val written = subject.text ?: file.state.value.of(subject.repository, id = null, original)
        return opened.copy(original = original, text = written ?: original)
    }

    private fun load() =
        tasks.load(isShown = true) {
            if (!state.value.isLoaded) open()
            if (state.value.previousTags == null) readPrevious()
        }

    private suspend fun open() {
        val defaultBranch = api.defaultBranch(repository)
        subject.id?.let { read(it, defaultBranch) }
        val shown = state.value
        val tag = shown.text.tag
        val hasTag = shown.isPublished || (tag.isNotEmpty() && api.hasTag(repository, tag))
        // 読んでいる間に選び直したタグは、選んだときに有無が分かっている
        state.update {
            it.copy(defaultBranch = defaultBranch, hasTag = if (it.text.tag == tag) hasTag else it.hasTag)
        }
    }

    private suspend fun read(
        id: Long,
        defaultBranch: String,
    ) {
        val stored = api.load(repository, id, defaultBranch)
        val text = file.state.value.of(repository, id, stored.text) ?: stored.text
        change {
            it.replaceText(
                it.copy(
                    original = stored.text,
                    text = text,
                    isPublished = !stored.isDraft,
                    staysDraft = stored.isDraft,
                ),
            )
        }
    }

    /** 前の版からの変更は、読めなくても Release を書ける */
    private fun readPrevious() {
        val shown = state.value
        tasks.readAlongside(onFailure = {}) {
            val tags = changesApi.previous(ReleaseRef(repository, shown.text.tag), shown.isPublished)
            state.update { it.copy(previousTags = tags) }
        }
    }

    /** 画面を閉じても残るように、書きかけが変わるたびに端末に保存する */
    private fun change(transform: (ReleaseEditorUiState) -> ReleaseEditorUiState) {
        val before = state.value
        val after = transform(before)
        state.value = after
        val original = after.original ?: return
        if (after.text != before.text) {
            tasks.runAlongside { file.update { it.keep(ReleaseDraft(repository, subject.id, original, after.text)) } }
        }
    }

    private fun writeNotes() {
        val shown = state.value
        if (shown.text.tag.isEmpty()) return
        tasks.change {
            val notes = api.notes(repository, shown.text.tag, shown.newTagTarget)
            change { it.add(notes) }
        }
    }

    private fun save(
        title: String,
        body: String,
    ) {
        change { it.write(title, body) }
        val shown = state.value
        val original = shown.original ?: return
        if (!shown.canSave) return
        val isDraft = !shown.isPublished && shown.staysDraft
        // 公開した後は、選び直したときだけ送る。古い版を直しただけで、最新版を変えないためである
        val isLatest = shown.text.label == ReleaseLabel.Latest
        val sendsLatest = !isDraft && (!shown.isPublished || isLatest != (original.label == ReleaseLabel.Latest))
        tasks.change {
            api.save(
                repository,
                subject.id,
                shown.text.copy(target = shown.newTagTarget),
                isDraft,
                isLatest = isLatest.takeIf { sendsLatest },
            )
            val saved = SavedRelease(ReleaseRef(repository, shown.text.tag).takeUnless { isDraft })
            // 端末から書きかけを消せなくても、同じ Release を 2 つ作らせない
            change { it.copy(text = original, saved = saved) }
        }
    }
}

sealed interface ReleaseEditorAction {
    /** 入力欄を開いたか、読めなかった */
    data object Load : ReleaseEditorAction

    /** 書きかけの文を変える */
    data class Write(
        val title: String,
        val body: String,
    ) : ReleaseEditorAction

    /** 名前が [word] に合う、メンションの候補を探す */
    data class FindPeople(
        val word: String,
    ) : ReleaseEditorAction

    /** 公開せずに、下書きとして残すかを選ぶ */
    data class SetDraft(
        val isDraft: Boolean,
    ) : ReleaseEditorAction

    data class Save(
        val title: String,
        val body: String,
    ) : ReleaseEditorAction

    /** 書きかけを捨てる */
    data object Discard : ReleaseEditorAction

    /** [ReleaseEditorUiState.saved] の画面を開いた */
    data object Opened : ReleaseEditorAction
}

/** 文のほかの項目を変える操作 */
sealed interface ReleaseTagAction : ReleaseEditorAction {
    data class FindTags(
        val word: String,
    ) : ReleaseTagAction

    data class PickTag(
        val tag: TagChoice,
    ) : ReleaseTagAction

    data class FindTargets(
        val word: String,
    ) : ReleaseTagAction

    data class PickTarget(
        val name: String,
    ) : ReleaseTagAction

    data class SetLabel(
        val label: ReleaseLabel,
    ) : ReleaseTagAction

    /** GitHub に、前の版からの変更を書いてもらう */
    data object WriteNotes : ReleaseTagAction
}

/** GitHub に送り終えた Release */
data class SavedRelease(
    /** 公開した Release。下書きなら null */
    val published: ReleaseRef?,
)

data class ReleaseEditorUiState(
    val repository: RepositoryRef,
    /** GitHub にある Release の番号。まだ無ければ null */
    val id: Long? = null,
    /** 書き始めたときに GitHub にあった内容。新しく作るなら空の内容。まだ読んでいなければ null */
    val original: ReleaseText? = null,
    val text: ReleaseText = ReleaseText(),
    val defaultBranch: String? = null,
    /** GitHub で公開している */
    val isPublished: Boolean = false,
    /** 公開せずに、下書きとして残す */
    val staysDraft: Boolean = false,
    /** 選んだタグが GitHub にある。無ければ、公開するときに GitHub が作る */
    val hasTag: Boolean = false,
    val previousTags: PreviousTags? = null,
    /** アプリが文を入れ替えた回数。増えたら、入力欄の文を入れ替える */
    val replaceCount: Int = 0,
    val tagChoices: Choices<TagChoice> = Choices(),
    val targetChoices: Choices<RefChoice> = Choices(),
    /** 見つけたメンションの候補 */
    val people: List<Person> = emptyList(),
    val progress: Progress = Progress(),
    /** 送り終えた Release。その画面を開くまで残す */
    val saved: SavedRelease? = null,
) {
    /** 新しいタグを付けるブランチ。今あるタグを選んでいれば null */
    val newTagTarget: String? get() = if (hasTag || text.tag.isEmpty()) null else text.target ?: defaultBranch

    /** この Release に入る変更の、新しい側。タグを選ぶまでは、これからタグを付けるブランチ */
    val head: String? get() = if (hasTag) text.tag else text.target ?: defaultBranch

    /** 前の版のタグ。まだ読んでいないか、前の版が無ければ null */
    val previous: String? get() = previousTags?.of(isPrerelease = text.label == ReleaseLabel.Prerelease)

    val isLoaded: Boolean get() = original != null && defaultBranch != null

    /** 公開した後にタグを変えると、別の Release に見えるため、公開する前だけ選べる */
    val canPickTag: Boolean get() = original != null && !isPublished

    /** 下書きは、タグを選ばなくても残せる */
    val canSave: Boolean
        get() =
            isLoaded && (text.tag.isNotEmpty() || staysDraft) && !progress.isChanging && saved == null &&
                (!isPublished || text != original)

    /** タグと同じ題名のままなら残さず、選ぶタグに合わせて変える */
    internal fun write(
        title: String,
        body: String,
    ): ReleaseEditorUiState =
        copy(text = text.copy(name = title.trim().takeIf { it.isNotEmpty() && it != text.tag }, body = body))

    internal fun pick(tag: TagChoice): ReleaseEditorUiState =
        replaceText(copy(text = text.copy(tag = tag.name), hasTag = !tag.isNew))

    internal fun pickTarget(name: String): ReleaseEditorUiState =
        copy(text = text.copy(target = name.takeIf { it != defaultBranch }))

    /** 書いた文は残し、その後に足す */
    internal fun add(notes: ReleaseNotes): ReleaseEditorUiState {
        val body = listOf(text.body.trimEnd(), notes.body).filter { it.isNotBlank() }.joinToString("\n\n")
        return replaceText(
            copy(text = text.copy(name = text.name ?: notes.name.takeIf { it != text.tag }, body = body)),
        )
    }

    internal fun replaceText(next: ReleaseEditorUiState): ReleaseEditorUiState =
        if (next.text.title == text.title && next.text.body == text.body) {
            next
        } else {
            next.copy(replaceCount = replaceCount + 1)
        }
}
