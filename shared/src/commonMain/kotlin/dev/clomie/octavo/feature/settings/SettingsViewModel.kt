package dev.clomie.octavo.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.Session
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val session: Session,
    private val opensGitHubLinks: () -> Boolean,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsUiState(opensLinks = opensGitHubLinks()))
    val state: StateFlow<SettingsUiState> = mutableState.asStateFlow()

    /** OS の設定で変わる項目を読み直す */
    fun refresh() = mutableState.update { it.copy(opensLinks = opensGitHubLinks()) }

    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }
}

data class SettingsUiState(
    /** PR のリンクを、このアプリで開くかどうか */
    val opensLinks: Boolean = false,
)
