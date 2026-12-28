package dev.clomie.octavo.feature.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.code.Document
import dev.clomie.octavo.core.code.DocumentApi
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.RepositoryRef
import dev.clomie.octavo.core.task.InstantChanges
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** リポジトリの紹介・最近の動き・README */
class OverviewViewModel(
    private val repository: RepositoryRef,
    private val api: OverviewApi,
    private val documentApi: DocumentApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(OverviewUiState())
    val state: StateFlow<OverviewUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** 後から埋めるものの読み込み。[tasks] で読むと、star を付け外ししたときに、途中でやめる */
    private val filling =
        TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(fillingError = progress.error) } }

    /** 貢献した人とライセンスの読み込み。最新のコミットを待たずに読める */
    private val crediting =
        TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(creditingError = progress.error) } }

    private val changes =
        InstantChanges(tasks, load = { api.load(repository) }) { loaded ->
            mutableState.update { it.copy(overview = loaded) }
        }

    /** README を読み終えたコミット */
    private var documented: String? = null

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) {
        crediting.load(isShown = false) { readCredits() }
        tasks.load(isShown = byUser || state.value.overview == null) {
            changes.reload()
            state.value.overview
                ?.latest
                ?.let { commit -> filling.load(isShown = false) { fill(commit) } }
        }
    }

    private suspend fun readCredits() {
        try {
            val credits = api.credits(repository)
            mutableState.update { it.copy(credits = credits) }
        } catch (e: GitHubException) {
            // 読めなければ、行を無いものとして、ほかの行を見せる
            mutableState.update { it.copy(credits = it.credits ?: OverviewCredits()) }
            throw e
        }
    }

    /** 遅いほうを待たずに、読めたものから見せる */
    private suspend fun fill(commit: LatestCommit) =
        coroutineScope {
            launch {
                val details = api.details(repository, commit)
                mutableState.update { it.copy(details = details) }
            }
            if (commit.sha != documented) {
                launch {
                    val readme = documentApi.readme(commit.root, commit.sha)
                    mutableState.update { it.copy(readme = readme) }
                    documented = commit.sha
                }
            }
        }

    /** GitHub の star を付けるか外す */
    fun setStarred(isOn: Boolean) {
        val overview = state.value.overview ?: return
        changes.perform({ it.starred(isOn) }) { api.setStarred(overview, isOn) }
    }
}

data class OverviewUiState(
    val overview: Overview? = null,
    val details: OverviewDetails = OverviewDetails(),
    /** まだ読んでいなければ null */
    val credits: OverviewCredits? = null,
    val readme: Document? = null,
    val progress: Progress = Progress(),
    /** 後から埋めるものを読めなかった理由 */
    private val fillingError: String? = null,
    private val creditingError: String? = null,
) {
    /** README を指す URL。リポジトリの URL でも、README の見出しを指せる */
    val readmeUrls: List<String>
        get() = listOfNotNull(readme?.url, overview?.latest?.let { "https://github.com/${it.root.repository}" })

    val error: String? get() = progress.error ?: fillingError ?: creditingError

    /** 並べる貢献した人とライセンス。遅ければ、README が読めたところで待つのをやめる。待っていれば null */
    internal val shownCredits: OverviewCredits? get() = credits ?: readme?.let { OverviewCredits() }
}
