package dev.clomie.octavo.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.task.Progress
import dev.clomie.octavo.core.task.TaskRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 利用者か organization のページ。[login] が null なら、ログインしている利用者のページを見せる */
class ProfileViewModel(
    private val login: String?,
    private val api: ProfileApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProfileUiState(login))
    val state: StateFlow<ProfileUiState> = mutableState.asStateFlow()

    private val tasks = TaskRunner(viewModelScope) { progress -> mutableState.update { it.copy(progress = progress) } }

    /** [byUser] が false なら、見せている内容を残したまま、進行を見せずに読み直す */
    fun refresh(byUser: Boolean) {
        tasks.load(isShown = byUser || state.value.profile == null) {
            val profile = api.load(login)
            mutableState.update { it.copy(profile = profile, isMissing = profile == null) }
            // README は大きいことがあるため、先に見出しを見せる
            if (profile != null) {
                val extras = api.extras(profile)
                mutableState.update { it.copy(readme = extras.readme, email = extras.email) }
            }
        }
    }

    /** フォローするか、フォローをやめる */
    fun setFollowed(isOn: Boolean) =
        tasks.change {
            val profile = state.value.profile ?: return@change
            api.setFollowed(profile, isOn)
            mutableState.update { it.copy(profile = profile.followed(isOn)) }
        }
}

data class ProfileUiState(
    /** 開くときに渡した名前 */
    private val opened: String?,
    val profile: Profile? = null,
    /** その名前の利用者も organization も無い */
    val isMissing: Boolean = false,
    val readme: ProfileReadme? = null,
    val email: String? = null,
    val progress: Progress = Progress(),
) {
    /** 自分のページを読み終えるまでは null */
    val login: String? get() = profile?.actor?.name ?: opened

    /** [tab] と同じ内容の、GitHub の Web の URL */
    internal fun url(tab: ProfileTab): String? = login?.let { tab.urlOf(it, profile?.isOrganization == true) }
}
