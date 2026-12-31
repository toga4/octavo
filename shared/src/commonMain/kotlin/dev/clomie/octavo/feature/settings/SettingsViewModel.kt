package dev.clomie.octavo.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.design.CodeTheme
import dev.clomie.octavo.core.github.Session
import dev.clomie.octavo.core.settings.AppTheme
import dev.clomie.octavo.core.settings.DisplaySettings
import dev.clomie.octavo.core.settings.DisplaySize
import dev.clomie.octavo.core.settings.InboxSwipes
import dev.clomie.octavo.core.settings.LineDisplay
import dev.clomie.octavo.core.settings.Triage
import dev.clomie.octavo.core.storage.JsonFile
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import dev.clomie.octavo.core.time.DatePattern
import dev.clomie.octavo.core.time.TimePattern
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val session: Session,
    private val displaySettings: JsonFile<DisplaySettings>,
    private val inboxSwipes: JsonFile<InboxSwipes>,
    version: String,
    private val opensGitHubLinks: () -> Boolean,
) : ViewModel() {
    val state: StateFlow<SettingsUiState>
        field =
        MutableStateFlow(
            SettingsUiState(displaySettings.state.value, inboxSwipes.state.value, version, opensGitHubLinks()),
        )

    private val tasks = TaskRunner(viewModelScope) { progress -> state.update { it.copy(progress = progress) } }

    init {
        viewModelScope.launch {
            displaySettings.state.collect { display -> state.update { it.copy(display = display) } }
        }
        viewModelScope.launch {
            inboxSwipes.state.collect { swipes -> state.update { it.copy(inboxSwipes = swipes) } }
        }
    }

    fun selectTheme(theme: AppTheme) = tasks.runAlongside { displaySettings.update { it.copy(theme = theme) } }

    fun selectSize(size: DisplaySize) = tasks.runAlongside { displaySettings.update { it.copy(size = size) } }

    fun selectDatePattern(pattern: DatePattern) =
        tasks.runAlongside { displaySettings.update { it.copy(datePattern = pattern) } }

    fun selectTimePattern(pattern: TimePattern) =
        tasks.runAlongside { displaySettings.update { it.copy(timePattern = pattern) } }

    /** 続けて押しても、押した回数ぶん進めるように、画面が持つ値ではなく保存してある値を変える */
    fun selectLineDisplay(lineDisplay: LineDisplay) =
        tasks.runAlongside { displaySettings.update { it.copy(lineDisplay = lineDisplay) } }

    fun stepCodeSize(step: Int) = tasks.runAlongside { displaySettings.update { it.withCodeSize(it.codeSize + step) } }

    fun selectCodeTheme(
        theme: CodeTheme,
        isDark: Boolean,
    ) = tasks.runAlongside { displaySettings.update { it.copy(codeThemes = it.codeThemes.with(theme, isDark)) } }

    fun selectSwipeRight(triage: Triage) = tasks.runAlongside { inboxSwipes.update { it.copy(right = triage) } }

    fun selectSwipeLeft(triage: Triage) = tasks.runAlongside { inboxSwipes.update { it.copy(left = triage) } }

    /** OS の設定で変わる項目を読み直す */
    fun refresh() = state.update { it.copy(opensLinks = opensGitHubLinks()) }

    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }
}

data class SettingsUiState(
    val display: DisplaySettings = DisplaySettings(),
    val inboxSwipes: InboxSwipes = InboxSwipes(),
    /** アプリの版 */
    val version: String,
    /** GitHub のリンクを、このアプリで開くかどうか */
    val opensLinks: Boolean = false,
    val progress: Progress = Progress(),
)
