package dev.clomie.octavo.feature.pull

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.PullRequestRef
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PullViewModel(
    private val ref: PullRequestRef,
    private val api: PullApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PullUiState(ref))
    val state: StateFlow<PullUiState> = mutableState.asStateFlow()

    private var loading: Job? = null

    /** [byUser] が false のときは、表示中の内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) {
        mutableState.update { it.copy(isLoading = byUser || it.pull == null) }
        if (loading?.isActive == true) return
        loading = launchReporting { reload() }
    }

    fun perform(action: PullAction) {
        val pull = mutableState.value.pull ?: return
        if (mutableState.value.isChanging) return
        mutableState.update { it.copy(isChanging = true) }
        launchReporting {
            api.perform(action, pull)
            reload()
        }
    }

    private suspend fun reload() {
        val pull = api.load(ref)
        mutableState.update { it.copy(pull = pull) }
    }

    private fun launchReporting(block: suspend () -> Unit): Job =
        viewModelScope.launch {
            mutableState.update { it.copy(error = null) }
            try {
                block()
            } catch (e: GitHubException) {
                mutableState.update { it.copy(error = e.message) }
            } finally {
                mutableState.update { it.copy(isLoading = false, isChanging = false) }
            }
        }
}

data class PullUiState(
    val ref: PullRequestRef,
    val pull: Pull? = null,
    val isLoading: Boolean = false,
    val isChanging: Boolean = false,
    val error: String? = null,
)
