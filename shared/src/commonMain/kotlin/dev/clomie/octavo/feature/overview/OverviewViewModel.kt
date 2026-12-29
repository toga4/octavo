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
import dev.clomie.octavo.core.task.readTogether
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** リポジトリの紹介・最近の動き・README */
class OverviewViewModel(
    private val repository: RepositoryRef,
    private val api: OverviewApi,
    private val documentApi: DocumentApi,
) : ViewModel() {
    val state: StateFlow<OverviewUiState>
        field = MutableStateFlow(OverviewUiState())

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    /** 後から埋めるものの読み込み。[tasks] で読むと、star を付け外ししたときに、途中でやめる */
    private val filling =
        TaskRunner(viewModelScope) { progress -> state.update { it.copy(fillingError = progress.error) } }

    /** 貢献した人とライセンスの読み込み。最新のコミットを待たずに読める */
    private val crediting =
        TaskRunner(viewModelScope) { progress -> state.update { it.copy(creditingError = progress.error) } }

    private val changes =
        InstantChanges(tasks, load = { api.load(repository) }) { loaded ->
            state.update { it.copy(overview = loaded) }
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
            state.update { it.copy(credits = credits) }
        } catch (e: GitHubException) {
            // 読めなければ、行を無いものとして、ほかの行を見せる
            state.update { it.copy(credits = it.credits ?: OverviewCredits()) }
            throw e
        }
    }

    /** 遅いほうを待たずに、読めたものから見せる */
    private suspend fun fill(commit: LatestCommit) =
        readTogether(
            {
                api.checks(commit, isKnown = state.value.details.checks != null) { read ->
                    showDetails { it.copy(checks = read) }
                }
            },
            {
                val count = api.commitCount(commit)
                showDetails { it.copy(commits = count) }
            },
            {
                val counts = api.counts(repository)
                showDetails { it.copy(branches = counts?.refs?.totalCount, releases = counts?.releases?.totalCount) }
            },
            { readReadme(commit) },
        )

    private suspend fun readReadme(commit: LatestCommit) {
        if (commit.sha == documented) return
        val readme = documentApi.readme(commit.root, commit.sha)
        state.update { it.copy(readme = readme) }
        documented = commit.sha
    }

    private fun showDetails(change: (OverviewDetails) -> OverviewDetails) =
        state.update { it.copy(details = change(it.details)) }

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
