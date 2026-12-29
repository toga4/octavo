package dev.clomie.octavo.feature.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.clomie.octavo.core.github.GitHubException
import dev.clomie.octavo.core.github.Session
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.io.IOException

class LoginViewModel(
    private val deviceFlow: DeviceFlow,
    private val session: Session,
) : ViewModel() {
    val state: StateFlow<LoginUiState>
        field = MutableStateFlow<LoginUiState>(LoginUiState.Requesting)

    init {
        start()
    }

    /** 端末に保存したログインを、もう一度読む */
    fun restore() {
        viewModelScope.launch { session.restore() }
    }

    /** 権限を足すためのログインをやめ、今のログインを続ける */
    fun cancel() {
        viewModelScope.launch { session.keepScopes() }
    }

    fun start() {
        state.value = LoginUiState.Requesting
        viewModelScope.launch {
            state.value =
                try {
                    val code = deviceFlow.requestCode(session.extraScope)
                    state.value = LoginUiState.Waiting(code.userCode, code.verificationUri)
                    when (val answer = deviceFlow.awaitAnswer(code)) {
                        is DeviceFlow.Answer.Approved -> {
                            session.signIn(answer.credentials)
                            return@launch
                        }

                        DeviceFlow.Answer.Denied -> {
                            LoginUiState.Failed("Access denied")
                        }

                        DeviceFlow.Answer.Expired -> {
                            LoginUiState.Failed("Expired")
                        }
                    }
                } catch (e: GitHubException) {
                    LoginUiState.Failed(e.message)
                } catch (_: IOException) {
                    LoginUiState.Failed("Can't save the sign-in")
                }
        }
    }
}

private val Session.extraScope: String? get() = (state.value as? Session.State.SignedIn)?.extraScope

sealed interface LoginUiState {
    data object Requesting : LoginUiState

    data class Waiting(
        val userCode: String,
        val verificationUri: String,
    ) : LoginUiState

    data class Failed(
        val reason: String,
    ) : LoginUiState
}
