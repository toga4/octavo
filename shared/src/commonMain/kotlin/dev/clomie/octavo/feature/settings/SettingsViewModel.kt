package dev.clomie.octavo.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.Session
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val session: Session,
) : ViewModel() {
    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }
}
