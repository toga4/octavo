package dev.clomie.octavo.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.query.QueryApi
import dev.clomie.octavo.core.query.QueryFinder
import dev.clomie.octavo.core.query.RemoteValues
import dev.clomie.octavo.core.query.Suggestion
import dev.clomie.octavo.core.query.withoutUnfinished
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 検索の言葉と範囲。見つけたものは、種類ごとの一覧が持つ */
class SearchViewModel(
    repository: RepositoryRef?,
    /** 初めに探す言葉。空なら、書くのを待つ */
    words: String,
    private val recent: JsonFile<RecentSearches>,
    queryApi: QueryApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SearchUiState(repository))
    val state: StateFlow<SearchUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    private val values =
        QueryFinder(queryApi, viewModelScope) { found -> mutableState.update { it.copy(values = found) } }

    init {
        viewModelScope.launch {
            recent.state.collect { saved -> mutableState.update { it.copy(recent = saved.words) } }
        }
        search(words)
    }

    fun perform(action: SearchAction) =
        when (action) {
            is SearchAction.Search -> search(action.words)
            is SearchAction.SetScope -> mutableState.update { it.copy(isInRepository = action.isInRepository) }
            is SearchAction.FindValues -> values.find(action.values, state.value.scope, action.word)
            is SearchAction.Forget -> tasks.runAlongside { recent.update { it.remove(action.words) } }
        }

    private fun search(text: String) {
        // 値の無い条件だけを書いて探すと、GitHub にあるすべてを並べてしまう
        val words = text.withoutUnfinished().trim()
        mutableState.update { it.copy(words = words) }
        if (words.isNotEmpty()) tasks.runAlongside { recent.update { it.add(words) } }
    }
}

data class SearchUiState(
    /** 検索を開いたリポジトリ。ホームから開いたら null */
    val repository: RepositoryRef? = null,
    /** [repository] の中だけを探す */
    val isInRepository: Boolean = repository != null,
    /** 探している言葉。まだ探していなければ空 */
    val words: String = "",
    val recent: List<String> = emptyList(),
    /** 書いている条件の値の候補 */
    val values: Map<RemoteValues, List<Suggestion>> = emptyMap(),
    val progress: Progress = Progress(),
) {
    /** 探すリポジトリ。GitHub の全体を探すなら null */
    internal val scope: RepositoryRef? get() = repository.takeIf { isInRepository }

    val request: SearchRequest?
        get() = if (words.isEmpty()) null else SearchRequest(words, scope)

    /** 今の範囲で探せる種類 */
    internal val kinds: List<SearchKind>
        get() = SearchKind.entries.filter { it.isInRepository || !isInRepository }
}

sealed interface SearchAction {
    /** [words] を探す。空なら、前に検索した言葉の一覧に戻る */
    data class Search(
        val words: String,
    ) : SearchAction

    /** 開いたリポジトリの中だけを探すか、GitHub の全体を探すか */
    data class SetScope(
        val isInRepository: Boolean,
    ) : SearchAction

    /** 名前が [word] に合う、条件の値の候補を探す */
    data class FindValues(
        val values: RemoteValues,
        val word: String,
    ) : SearchAction

    /** 前に検索した言葉の一覧から [words] を消す */
    data class Forget(
        val words: String,
    ) : SearchAction
}
