package dev.clomie.octavo.feature.diff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.commit.Commit
import dev.clomie.octavo.core.commit.PullHistoryApi
import dev.clomie.octavo.core.github.PullRequestRef
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** PR のすべてのコミットを読む */
class CommitsViewModel(
    private val ref: PullRequestRef,
    private val api: PullHistoryApi,
) : ViewModel() {
    val state: StateFlow<CommitsUiState>
        field = MutableStateFlow(CommitsUiState(ref))

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    /** 差分のタブを見せるときに呼ぶ。まだ読んでいないか、PR の最新のコミット [head] が一覧に無ければ読む。[head] が分からなければ空にする */
    fun show(head: String) {
        val commits = state.value.commits
        if (commits == null || (head.isNotEmpty() && commits.none { it.sha == head })) refresh(byUser = false)
    }

    /** [byUser] が false のときは、表示中の一覧を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) =
        tasks.load(isShown = byUser || state.value.commits == null) {
            val history = api.load(ref)
            state.update { it.copy(commits = history.commits, reviewed = history.reviewedCommit) }
        }
}

data class CommitsUiState(
    val ref: PullRequestRef,
    /** 新しい順のコミット。まだ読んでいなければ null */
    val commits: List<Commit>? = null,
    /** 見ている人が、前回のレビューで見たコミット。レビューしていなければ null */
    val reviewed: String? = null,
    val progress: Progress = Progress(),
)
